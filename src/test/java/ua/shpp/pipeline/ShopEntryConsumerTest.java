package ua.shpp.pipeline;

import org.junit.jupiter.api.Test;
import ua.shpp.db.DbRepository;
import ua.shpp.dto.ShopEntryDto;
import ua.shpp.validation.DtoValidator;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ShopEntryConsumerTest {
    @Test
    void call_returnsAccumulatedCountOnPoisonPillWithoutInsertingIt() throws InterruptedException, ExecutionException, TimeoutException {
        // arrange
        int capacity = 5000;
        BlockingQueue<List<ShopEntryDto>> queue = new ArrayBlockingQueue<>(capacity);
        List<ShopEntryDto> poisonPill = new ArrayList<>();
        DtoValidator validator = new DtoValidator();
        DbRepository dbRepository = mock(DbRepository.class); // Mock or stub as needed

        try (ExecutorService consumerExecutor = Executors.newFixedThreadPool(1)) {
            // act
            Future<Integer> consumerFuture = consumerExecutor.submit(
                    new ShopEntryConsumer(validator, queue, poisonPill, dbRepository));
            try {
                queue.put(poisonPill);
                int insertedCount = consumerFuture.get(5, TimeUnit.SECONDS);
                // assert
                assertEquals(0, insertedCount);
                verify(dbRepository, never()).batchInsertShopEntries(anyList());
            } finally {
                consumerFuture.cancel(true);
            }
        }
    }

    @Test
    void call_passesOnlyAcceptedRecordsToRepository() throws InterruptedException, ExecutionException, TimeoutException {
        // arrange
        int capacity = 5000;
        BlockingQueue<List<ShopEntryDto>> queue = new ArrayBlockingQueue<>(capacity);
        List<ShopEntryDto> poisonPill = new ArrayList<>();
        DtoValidator validator = new DtoValidator();
        DbRepository dbRepository = mock(DbRepository.class); // Mock or stub as needed

        ShopEntryDto validEntry = new ShopEntryDto(1, 1, 10);
        ShopEntryDto invalidEntry = new ShopEntryDto(2, 2, -5); // Invalid due to negative stock quantity
        List<ShopEntryDto> batch = List.of(validEntry, invalidEntry);

        try (ExecutorService consumerExecutor = Executors.newFixedThreadPool(1)) {
            // act
            Future<Integer> consumerFuture = consumerExecutor.submit(
                    new ShopEntryConsumer(validator, queue, poisonPill, dbRepository));
            try {
                queue.put(batch);
                queue.put(poisonPill);
                consumerFuture.get(5, TimeUnit.SECONDS);
                // assert
                verify(dbRepository).batchInsertShopEntries(List.of(validEntry));
                verifyNoMoreInteractions(dbRepository);
            } finally {
                consumerFuture.cancel(true);
            }
        }
    }

    @Test
    void call_skipsFullyRejectedBatchAndContinuesWithNextBatch() throws InterruptedException, ExecutionException, TimeoutException {
        // arrange
        int capacity = 3;
        BlockingQueue<List<ShopEntryDto>> queue = new ArrayBlockingQueue<>(capacity);
        List<ShopEntryDto> poisonPill = new ArrayList<>();
        DtoValidator validator = new DtoValidator();
        DbRepository dbRepository = mock(DbRepository.class); // Mock or stub as needed

        ShopEntryDto invalidEntry1 = new ShopEntryDto(1, 1, -10); // Invalid due to negative stock quantity
        ShopEntryDto invalidEntry2 = new ShopEntryDto(2, 2, -5); // Invalid due to negative stock quantity
        List<ShopEntryDto> fullyRejectedBatch = List.of(invalidEntry1, invalidEntry2);

        ShopEntryDto validEntry1 = new ShopEntryDto(3, 3, 15);
        ShopEntryDto validEntry2 = new ShopEntryDto(4, 4, 20);
        List<ShopEntryDto> nextBatch = List.of(validEntry1, validEntry2);

        try (ExecutorService consumerExecutor = Executors.newFixedThreadPool(1)) {
            // act
            Future<Integer> consumerFuture = consumerExecutor.submit(
                    new ShopEntryConsumer(validator, queue, poisonPill, dbRepository));
            try {
                queue.put(fullyRejectedBatch);
                queue.put(nextBatch);
                queue.put(poisonPill);
                consumerFuture.get(5, TimeUnit.SECONDS);
                // assert
                verify(dbRepository).batchInsertShopEntries(List.of(validEntry1, validEntry2));
                verifyNoMoreInteractions(dbRepository);
            } finally {
                consumerFuture.cancel(true);
            }
        }
    }

    @Test
    void call_returnsSumOfInsertedRowCountsReportedByRepository() throws InterruptedException, ExecutionException, TimeoutException {
        // arrange
        int capacity = 3;
        BlockingQueue<List<ShopEntryDto>> queue = new ArrayBlockingQueue<>(capacity);
        List<ShopEntryDto> poisonPill = new ArrayList<>();
        DtoValidator validator = new DtoValidator();
        DbRepository dbRepository = mock(DbRepository.class); // Mock or stub as needed
        ShopEntryDto validEntry1 = new ShopEntryDto(1, 1, 10);
        ShopEntryDto validEntry2 = new ShopEntryDto(2, 2, 20);
        List<ShopEntryDto> batch1 = List.of(validEntry1, validEntry2);
        ShopEntryDto validEntry3 = new ShopEntryDto(3, 3, 20);
        List<ShopEntryDto> batch2 = List.of(validEntry3);


        when(dbRepository.batchInsertShopEntries(batch1)).thenReturn(1); //1 el of batch lost cause of conflict
        when(dbRepository.batchInsertShopEntries(batch2)).thenReturn(1);

        try (ExecutorService consumerExecutor = Executors.newFixedThreadPool(1)) {
            // act
            Future<Integer> consumerFuture = consumerExecutor.submit(
                    new ShopEntryConsumer(validator, queue, poisonPill, dbRepository));
            try {
                queue.put(batch1);
                queue.put(batch2);
                queue.put(poisonPill);
                int totalInsertedCount = consumerFuture.get(5, TimeUnit.SECONDS);
                // assert
                assertEquals(2, totalInsertedCount);
            } finally {
                consumerFuture.cancel(true);
            }
        }
    }

    @Test
    void call_skipsFailedBatchWithoutRetryAndContinuesInsertingRemainingBatches() throws InterruptedException, ExecutionException, TimeoutException {
        // arrange
        int capacity = 4;
        BlockingQueue<List<ShopEntryDto>> queue = new ArrayBlockingQueue<>(capacity);
        List<ShopEntryDto> poisonPill = new ArrayList<>();
        DtoValidator validator = new DtoValidator();
        DbRepository dbRepository = mock(DbRepository.class); // Mock or stub as needed
        ShopEntryDto validEntry1 = new ShopEntryDto(1, 1, 10);
        ShopEntryDto validEntry2 = new ShopEntryDto(2, 2, 20);
        ShopEntryDto validEntry3 = new ShopEntryDto(3, 3, 20);
        ShopEntryDto validEntry4 = new ShopEntryDto(4, 4, 30);
        List<ShopEntryDto> batch1 = List.of(validEntry1, validEntry2);
        List<ShopEntryDto> batch2 = List.of(validEntry3);
        List<ShopEntryDto> batch3 = List.of(validEntry4);

        when(dbRepository.batchInsertShopEntries(batch1)).thenReturn(2);
        when(dbRepository.batchInsertShopEntries(batch2)).thenThrow(new RuntimeException("DB error"));
        when(dbRepository.batchInsertShopEntries(batch3)).thenReturn(1);

        try (ExecutorService consumerExecutor = Executors.newFixedThreadPool(1)) {
            // act
            Future<Integer> consumerFuture = consumerExecutor.submit(
                    new ShopEntryConsumer(validator, queue, poisonPill, dbRepository));
            try {
                queue.put(batch1);
                queue.put(batch2);
                queue.put(batch3);
                queue.put(poisonPill);
                int totalInsertedCount = consumerFuture.get(5, TimeUnit.SECONDS);
                // assert
                verify(dbRepository).batchInsertShopEntries(batch1);
                verify(dbRepository).batchInsertShopEntries(batch2);
                verify(dbRepository).batchInsertShopEntries(batch3);
                verifyNoMoreInteractions(dbRepository);
                assertEquals(3, totalInsertedCount);
            } finally {
                consumerFuture.cancel(true);
            }
        }
    }

    @Test
    void call_propagatesValidatorException() throws InterruptedException {
        // arrange
        int capacity = 3;
        BlockingQueue<List<ShopEntryDto>> queue = new ArrayBlockingQueue<>(capacity);
        List<ShopEntryDto> poisonPill = new ArrayList<>();
        DtoValidator validator = mock(DtoValidator.class);
        DbRepository dbRepository = mock(DbRepository.class);
        ShopEntryDto invalidEntry = new ShopEntryDto(1, 1, -10); // Invalid due to negative stock quantity
        List<ShopEntryDto> batch = List.of(invalidEntry);

        RuntimeException expected = new RuntimeException("Some error in validator");
        when(validator.isValid(invalidEntry)).thenThrow(expected);

        try (ExecutorService consumerExecutor = Executors.newFixedThreadPool(1)) {
            // act
            Future<Integer> consumerFuture = consumerExecutor.submit(
                    new ShopEntryConsumer(validator, queue, poisonPill, dbRepository));
            try {
                queue.put(batch);
                queue.put(poisonPill);
                ExecutionException thrown = assertThrows(
                        ExecutionException.class, () -> consumerFuture.get(5, TimeUnit.SECONDS)
                );
                //assert
                assertSame(expected, thrown.getCause());
            } finally {
                consumerFuture.cancel(true);
            }
        }
    }

    @Test
    void call_propagatesInterruptionWhileWaitingForBatch() throws InterruptedException {
        // arrange
        List<ShopEntryDto> poisonPill = new ArrayList<>();
        DtoValidator validator = mock(DtoValidator.class);
        DbRepository dbRepository = mock(DbRepository.class);
        BlockingQueue<List<ShopEntryDto>> queueMock = mock(BlockingQueue.class);

        InterruptedException expected = new InterruptedException("InterruptedException during queue.take()");
        when(queueMock.take()).thenThrow(expected);

        try (ExecutorService consumerExecutor = Executors.newFixedThreadPool(1)) {
            // act
            Future<Integer> consumerFuture = consumerExecutor.submit(
                    new ShopEntryConsumer(validator, queueMock, poisonPill, dbRepository));
            try {
                ExecutionException thrown = assertThrows(
                        ExecutionException.class, () -> consumerFuture.get(5, TimeUnit.SECONDS)
                );
                //assert
                assertSame(expected, thrown.getCause());
            } finally {
                consumerFuture.cancel(true);
            }
        }
    }




}
