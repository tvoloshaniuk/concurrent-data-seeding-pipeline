package ua.shpp.pipeline;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.shpp.config.AppConfig;
import ua.shpp.db.DbRepository;
import ua.shpp.dto.ShopEntryDto;
import ua.shpp.exceptions.RowCountMismatchException;
import ua.shpp.generation.ShopEntryGenerator;
import ua.shpp.utils.CatalogDimensions;
import ua.shpp.validation.DtoValidator;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.*;

public class ProducerConsumerPipeline {


    private static final List<ShopEntryDto> POISON_PILL = new ArrayList<>();
    private static final Logger log = LoggerFactory.getLogger(ProducerConsumerPipeline.class);

    public static void execute(CatalogDimensions dimensions, DtoValidator validator, AppConfig config,
                               DbRepository dbRepository)
            throws ExecutionException, InterruptedException
    {
        BlockingQueue<List<ShopEntryDto>> queue = new ArrayBlockingQueue<>(config.queueCapacity());
        execute(dimensions, validator, config, dbRepository, queue);
    }

    static void execute(CatalogDimensions dimensions, DtoValidator validator, AppConfig config,
                        DbRepository dbRepository, BlockingQueue<List<ShopEntryDto>> queue)
            throws ExecutionException, InterruptedException
    {
        ShopEntryGenerator generator = new ShopEntryGenerator(config.invalidRatePercent(), config.maxStockQuantity());

        List<Future<Integer>> producerFutures = new ArrayList<>();
        int producerGeneratedCount = 0;
        List<Future<Integer>> consumerFutures = new ArrayList<>();
        int consumerInsertedCount = 0;

        try (
                ExecutorService producerExecutor = Executors.newFixedThreadPool(config.producerThreadPoolSize());
                ExecutorService consumerExecutor = Executors.newFixedThreadPool(config.consumerThreadPoolSize())
        ) {
            //start producer
            long producerStartTime = System.currentTimeMillis();
            for (int shopId = 1; shopId <= dimensions.shopsSize(); shopId++) {
                producerFutures.add(producerExecutor.submit(
                        new ShopEntryProducerSubtask(generator, queue, shopId, config.batchSize(), dimensions))
                );
            }
            log.info("Submitted {} producer tasks (pool size {}), waiting for completion...",
                    dimensions.shopsSize(), config.producerThreadPoolSize());
            //start consumer
            long consumerStartTime = System.currentTimeMillis();
            for (int i = 0; i < config.consumerThreadPoolSize(); i++) {
                consumerFutures.add(consumerExecutor.submit(
                        new ShopEntryConsumer(validator, queue, POISON_PILL, dbRepository)));
            }
            log.info("Submitted {} consumer tasks (pool size {}), waiting for completion...",
                    config.consumerThreadPoolSize(), config.consumerThreadPoolSize());

            // wait for producers to finish
            for (Future<Integer> future : producerFutures) {
                producerGeneratedCount += future.get();
            }
            long producerTotalTime = System.currentTimeMillis() - producerStartTime;
            String producerRowsPerSec = rowsPerSec(producerGeneratedCount, producerTotalTime);
            log.info("Producer generated {} entries in {} ms; {} rows/sec",
                    producerGeneratedCount, producerTotalTime, producerRowsPerSec);
            // send poison pills to consumers
            for (int i = 0; i < config.consumerThreadPoolSize(); i++) {
                queue.put(POISON_PILL);
            }
            log.info("Sent {} poison pills to consumers", config.consumerThreadPoolSize());
            // wait for consumers to finish
            for (Future<Integer> future : consumerFutures) {
                consumerInsertedCount += future.get();
            }
            long consumerTotalTime = System.currentTimeMillis() - consumerStartTime;
            long totalExecTime = System.currentTimeMillis() - producerStartTime;
            String consumerRowsPerSec = rowsPerSec(consumerInsertedCount, consumerTotalTime);
            log.info("Consumer inserted {} entries in {} ms; {} rows/sec",
                    consumerInsertedCount, consumerTotalTime, consumerRowsPerSec);

            log.info("Total execution time: {} ms", totalExecTime);
            logSummary(config, producerGeneratedCount, consumerInsertedCount, producerTotalTime, consumerTotalTime,
                    producerRowsPerSec, consumerRowsPerSec);
            verifyTargetReached(config, consumerInsertedCount);

        }
    }

    private static String rowsPerSec(long rows, long millis) {
        if (millis <= 0) {
            return "n/a";
        }
        return String.format(Locale.ROOT, "%.1f", rows * 1000.0 / millis);
    }

    private static void logSummary(AppConfig config, long generatedRows, long insertedRows,
                                   long producerMillis, long consumerMillis,
                                   String producerRowsPerSec, String consumerRowsPerSec) {
        log.info("Pipeline finished: generated={}, inserted={}, target={}",
                generatedRows, insertedRows, config.shopEntryTarget());

        log.info("Generation: {} rows in {} ms ({} rows/sec). " +
                        "Insertion: {} rows in {} ms ({} rows/sec)",
                generatedRows, producerMillis, producerRowsPerSec,
                insertedRows, consumerMillis, consumerRowsPerSec);
    }

    /*
     * Required at least shopEntryTarget rows in the end.
     * If not, throws exception because the data set is unusable for the search.
     */
    private static void verifyTargetReached(AppConfig config, int consumerInsertedCount) {
        if (consumerInsertedCount < config.shopEntryTarget()) {
            throw new RowCountMismatchException(String.format(
                    "Inserted %d ShopEntry rows, which is below the required target of %d. "
                            + "Batches were lost during insertion - see the earlier consumer errors.",
                    consumerInsertedCount, config.shopEntryTarget()));
        }
    }
}
