package ua.shpp.pipeline;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.shpp.db.DbRepository;
import ua.shpp.dto.ShopEntryDto;
import ua.shpp.validation.DtoValidator;

import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.Callable;

public class ShopEntryConsumer implements Callable<Integer> {
    private static final Logger log = LoggerFactory.getLogger(ShopEntryConsumer.class);
    private final DbRepository dbRepository;
    private final DtoValidator validator;
    private final BlockingQueue<List<ShopEntryDto>> queue;
    private final List<ShopEntryDto> poisonPill;

    public ShopEntryConsumer(DtoValidator validator, BlockingQueue<List<ShopEntryDto>> queue,
                             List<ShopEntryDto> poisonPill, DbRepository dbRepository) {
        this.dbRepository = dbRepository;
        this.validator = validator;
        this.queue = queue;
        this.poisonPill = poisonPill;
    }

    @Override
    public Integer call() throws InterruptedException {
        String consumerName = Thread.currentThread().getName();
        List<ShopEntryDto> batch;
        int insertedRows = 0;
        int consumedBatches = 0;
        int failedBatches = 0;

        while ((batch = queue.take()) != poisonPill) {
            List<ShopEntryDto> validBatch = batch.stream()
                    .filter(validator::isValid)
                    .toList();

            if (validBatch.size() != batch.size()) {
                log.warn("Consumer {}: {} of {} entries in batch failed validation and were dropped",
                        consumerName, batch.size() - validBatch.size(), batch.size());
            }
            if (validBatch.isEmpty()) {
                log.debug("Consumer {}: all entries in batch failed validation, skipping database insert", consumerName);
                continue;
            }
            try {
                insertedRows += dbRepository.batchInsertShopEntries(validBatch);
                consumedBatches++;
                if (consumedBatches % 100 == 0) {
                    log.info("Consumer {}: {} batches processed, {} rows inserted so far",
                            consumerName, consumedBatches, insertedRows);
                }
            } catch (RuntimeException e) {
                failedBatches++;
                logBatchFail(consumerName, validBatch, failedBatches, e);
            }
        }

        log.info("Consumer {}: received poison pill, stopping after {} batches ({} failed), {} rows inserted",
                consumerName, consumedBatches, failedBatches, insertedRows);
        return insertedRows;
    }

    private void logBatchFail(String consumerName, List<ShopEntryDto> batch, int failedBatches, Throwable e) {
        log.error("Consumer {}: batch of {} entries failed to insert and is lost (failedBatches={})",
                consumerName, batch.size(), failedBatches, e);
    }

}
