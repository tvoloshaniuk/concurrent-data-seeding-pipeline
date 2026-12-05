package ua.shpp.pipeline;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import ua.shpp.config.AppConfig;
import ua.shpp.db.DbRepository;
import ua.shpp.dto.ShopEntryDto;
import ua.shpp.exceptions.RowCountMismatchException;
import ua.shpp.utils.CatalogDimensions;
import ua.shpp.validation.DtoValidator;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/* Integration test for Producer-Consumer pipeline (but with the mocked database) */
public class ProducerConsumerPipelineTest {

    @Test
    public void execute_deliversEveryShopItemPairExactlyOnce() {
        // arrange
        AppConfig config = new AppConfig(
                "dbUrlNotUsed",
                "dbUserNotUsed",
                "dbPasswordNotUsed",
                4,
                2,
                2,
                2,
                6,
                1,
                100,
                0,
                false,
                false,
                "itemTypeNameNotUsed"
        );

        DbRepository dbRepository = mock(DbRepository.class);
        when(dbRepository.batchInsertShopEntries(anyList())) // db mocked like all inserts succeed
                .thenAnswer(invocation -> ((List<?>) invocation.getArgument(0)).size());
        CatalogDimensions dimensions = new CatalogDimensions(2, 3);
        Set<List<Integer>> expectedPairs = Set.of( // pairs of (shopId, itemId) in random order (Set)
                List.of(1, 1), List.of(1, 2), List.of(1, 3),
                List.of(2, 1), List.of(2, 2), List.of(2, 3)
        );

        try (DtoValidator validator = new DtoValidator()) {
            // act
            assertTimeoutPreemptively(
                    Duration.ofSeconds(5),
                    () -> ProducerConsumerPipeline.execute(dimensions, validator, config, dbRepository)
            );

            // assert
            ArgumentCaptor<List<ShopEntryDto>> batches = ArgumentCaptor.captor();
            verify(dbRepository, atLeastOnce()).batchInsertShopEntries(batches.capture());

            List<List<Integer>> actualPairs = new ArrayList<>();
            for (List<ShopEntryDto> batch : batches.getAllValues()) {
                for (ShopEntryDto entry : batch) {
                    actualPairs.add(List.of(entry.shopId(), entry.itemId()));
                }
            }

            assertEquals(6, actualPairs.size());
            assertEquals(expectedPairs, new HashSet<>(actualPairs));
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {6, 5})
        // target <= 6 entries, so no exception should be thrown
    void execute_doesNotThrowWhenInsertedRowsMeetOrExceedTarget(int target) {
        // arrange
        AppConfig config = new AppConfig(
                "dbUrlNotUsed",
                "dbUserNotUsed",
                "dbPasswordNotUsed",
                4,
                2,
                2,
                2,
                target,
                1,
                100,
                0,
                false,
                false,
                "itemTypeNameNotUsed"
        );

        DbRepository dbRepository = mock(DbRepository.class);
        when(dbRepository.batchInsertShopEntries(anyList())) // it's mocked like all batch inserts into db succeeded
                .thenAnswer(invocation -> ((List<?>) invocation.getArgument(0)).size());
        // 2shops * 3items = 6entries to insert
        CatalogDimensions dimensions = new CatalogDimensions(2, 3);

        try (DtoValidator validator = new DtoValidator()) {
            // act & assert
            assertTimeoutPreemptively(
                    Duration.ofSeconds(5),
                    () -> ProducerConsumerPipeline.execute(dimensions, validator, config, dbRepository)
            );
        }
    }

    @Test
    void execute_throwsRowCountMismatchExceptionWhenInsertedRowsAreBelowTarget() {
        int target = 7; // target > 6 entries, so RowCountMismatchException should be thrown
        AppConfig config = new AppConfig(
                "dbUrlNotUsed",
                "dbUserNotUsed",
                "dbPasswordNotUsed",
                4,
                2,
                2,
                2,
                target,
                1,
                100,
                0,
                false,
                false,
                "itemTypeNameNotUsed"
        );

        DbRepository dbRepository = mock(DbRepository.class);
        when(dbRepository.batchInsertShopEntries(anyList()))
                .thenAnswer(invocation -> ((List<?>) invocation.getArgument(0)).size());
        // 2shops * 3items = 6entries to insert
        CatalogDimensions dimensions = new CatalogDimensions(2, 3);

        try (DtoValidator validator = new DtoValidator()) {
            assertTimeoutPreemptively(
                    Duration.ofSeconds(5),
                    () -> assertThrows(
                            RowCountMismatchException.class,
                            () -> ProducerConsumerPipeline.execute(dimensions, validator, config, dbRepository)
                    )
            );
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {4, 3})
    void execute_doesNotThrowWhenInsertedRowsMeetOrExceedTargetDespiteFailedBatches(int target) {
        AppConfig config = new AppConfig(
                "dbUrlNotUsed",
                "dbUserNotUsed",
                "dbPasswordNotUsed",
                4,
                2,
                2,
                2,
                target,
                1,
                100,
                0,
                false,
                false,
                "itemTypeNameNotUsed"
        );

        DbRepository dbRepository = mock(DbRepository.class);
        when(dbRepository.batchInsertShopEntries(anyList()))
                .thenAnswer(invocation -> {
                    List<?> batch = invocation.getArgument(0);
                    if (batch.size() == 1) {
                        throw new RuntimeException("Batch insertion failed");
                    }
                    return batch.size();
                });
        CatalogDimensions dimensions = new CatalogDimensions(2, 3);

        try (DtoValidator validator = new DtoValidator()) {
            assertTimeoutPreemptively(
                    Duration.ofSeconds(5),
                    () -> ProducerConsumerPipeline.execute(dimensions, validator, config, dbRepository)
            );
            verify(dbRepository, times(2))
                    .batchInsertShopEntries(argThat(batch -> batch.size() == 1));
        }
    }

    @Test
    void execute_throwsWhenLostBatchesPushTheTotalBelowTarget() {
        int target = 5;
        AppConfig config = new AppConfig(
                "dbUrlNotUsed",
                "dbUserNotUsed",
                "dbPasswordNotUsed",
                4,
                2,
                2,
                2,
                target,
                1,
                100,
                0,
                false,
                false,
                "itemTypeNameNotUsed"
        );

        DbRepository dbRepository = mock(DbRepository.class);
        when(dbRepository.batchInsertShopEntries(anyList()))
                .thenAnswer(invocation -> {
                    List<?> batch = invocation.getArgument(0);
                    if (batch.size() == 1) {
                        throw new RuntimeException("Batch insertion failed");
                    }
                    return batch.size();
                });
        CatalogDimensions dimensions = new CatalogDimensions(2, 3);

        try (DtoValidator validator = new DtoValidator()) {
            assertTimeoutPreemptively(
                    Duration.ofSeconds(5),
                    () -> assertThrows(
                            RowCountMismatchException.class, // 4 < target=5, so exception should be thrown
                            () -> ProducerConsumerPipeline.execute(dimensions, validator, config, dbRepository)
                    )
            );
            verify(dbRepository, times(2))
                    .batchInsertShopEntries(argThat(batch -> batch.size() == 1));
        }
    }

    //todo generated by AI (so complicated, and I think excessive)
    @Test
    void execute_processesAllRowsAfterConsumersResumeFromAFullQueue() throws Exception {
        AppConfig config = new AppConfig(
                "dbUrlNotUsed",
                "dbUserNotUsed",
                "dbPasswordNotUsed",
                1,
                1,
                1,
                2,
                6,
                1,
                100,
                0,
                false,
                false,
                "itemTypeNameNotUsed"
        );

        CountDownLatch insertionStarted = new CountDownLatch(1);
        CountDownLatch allowInsertion = new CountDownLatch(1);
        CountDownLatch putAttemptedOnFullQueue = new CountDownLatch(1);
        CountDownLatch thirdBatchQueued = new CountDownLatch(1);
        Set<Thread> pipelineThreads = ConcurrentHashMap.newKeySet();

        BlockingQueue<List<ShopEntryDto>> queue = new ArrayBlockingQueue<>(config.queueCapacity()) {
            @Override
            public void put(List<ShopEntryDto> batch) throws InterruptedException {
                pipelineThreads.add(Thread.currentThread());
                boolean isThirdBatch = !batch.isEmpty() && batch.getFirst().itemId() == 5;
                if (isThirdBatch && remainingCapacity() == 0) {
                    putAttemptedOnFullQueue.countDown();
                }
                super.put(batch);
                if (isThirdBatch) {
                    thirdBatchQueued.countDown();
                }
            }

            @Override
            public List<ShopEntryDto> take() throws InterruptedException {
                pipelineThreads.add(Thread.currentThread());
                return super.take();
            }
        };

        DbRepository dbRepository = mock(DbRepository.class);
        when(dbRepository.batchInsertShopEntries(anyList()))
                .thenAnswer(invocation -> {
                    insertionStarted.countDown();
                    allowInsertion.await(); // block consumers until we release them
                    return ((List<?>) invocation.getArgument(0)).size();
                });
        CatalogDimensions dimensions = new CatalogDimensions(1, 6);

        try (
                DtoValidator validator = new DtoValidator();
                ExecutorService pipelineExecutor = Executors.newSingleThreadExecutor())
        {
            Future<?> pipelineFuture = pipelineExecutor.submit(() -> {
                ProducerConsumerPipeline.execute(dimensions, validator, config, dbRepository, queue);
                return null;
            });
            try {
                assertTrue(insertionStarted.await(5, TimeUnit.SECONDS));
                assertTrue(putAttemptedOnFullQueue.await(5, TimeUnit.SECONDS));
                assertEquals(1, queue.size());
                assertEquals(1L, thirdBatchQueued.getCount());
                verify(dbRepository, times(1)).batchInsertShopEntries(anyList());

                allowInsertion.countDown();
                pipelineFuture.get(5, TimeUnit.SECONDS);
                assertEquals(0L, thirdBatchQueued.getCount());

                ArgumentCaptor<List<ShopEntryDto>> batches = ArgumentCaptor.captor();
                verify(dbRepository, times(3)).batchInsertShopEntries(batches.capture());
                List<List<Integer>> actualPairs = new ArrayList<>();
                for (List<ShopEntryDto> batch : batches.getAllValues()) {
                    for (ShopEntryDto entry : batch) {
                        actualPairs.add(List.of(entry.shopId(), entry.itemId()));
                    }
                }
                Set<List<Integer>> expectedPairs = Set.of(
                        List.of(1, 1), List.of(1, 2), List.of(1, 3),
                        List.of(1, 4), List.of(1, 5), List.of(1, 6)
                );
                assertEquals(6, actualPairs.size());
                assertEquals(expectedPairs, new HashSet<>(actualPairs));
            } finally {
                allowInsertion.countDown();
                for (Thread thread : pipelineThreads) {
                    thread.interrupt();
                }
                pipelineFuture.cancel(true);
            }
        }
    }
}
