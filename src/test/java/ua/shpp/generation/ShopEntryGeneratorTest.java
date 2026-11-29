package ua.shpp.generation;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import ua.shpp.dto.ShopEntryDto;

import java.util.List;
import java.util.Random;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ShopEntryGeneratorTest {
    private static final int VALID = 0;
    private static final int INVALID = -1;

    /* Only valid */

    @Test
    void generateForShop_returnsCatalogSizeEntriesWhenInvalidRateIsZero() {
        int invalidRatePercent = 0;
        int maxStockQuantity = 100;
        ShopEntryGenerator generator = new ShopEntryGenerator(invalidRatePercent, maxStockQuantity);
        int shopId = 1;
        int shopCount = 5;
        int itemCatalogSize = 10;
        //act
        List<ShopEntryDto> generatedEntries = generator.generateForShop(shopId, shopCount, itemCatalogSize);
        //assert
        assertEquals(itemCatalogSize, generatedEntries.size());
    }

    @Test
    void generateForShop_generatesEveryValidItemIdExactlyOnceInAscendingOrder() {
        int invalidRatePercent = 0;
        int maxStockQuantity = 100;
        ShopEntryGenerator generator = new ShopEntryGenerator(invalidRatePercent, maxStockQuantity);
        int shopId = 2;
        int shopCount = 5;
        int itemCatalogSize = 10;
        //act
        List<ShopEntryDto> generatedEntries = generator.generateForShop(shopId, shopCount, itemCatalogSize);
        //assert
        assertEquals(itemCatalogSize, generatedEntries.size());
        for (int i = 0; i < generatedEntries.size(); i++) {
            ShopEntryDto entry = generatedEntries.get(i);
            assertEquals(i + 1, entry.itemId());
            assertEquals(shopId, entry.shopId());
            assertTrue(entry.itemCount() >= 0 && entry.itemCount() <= maxStockQuantity);
        }
    }

    @Test
    void generateForShop_generatesZeroItemCountsWhenMaxStockQuantityIsZero() {
        int invalidRatePercent = 0;
        int maxStockQuantity = 0;
        ShopEntryGenerator generator = new ShopEntryGenerator(invalidRatePercent, maxStockQuantity);
        int shopId = 4;
        int shopCount = 5;
        int itemCatalogSize = 10;
        //act
        List<ShopEntryDto> generatedEntries = generator.generateForShop(shopId, shopCount, itemCatalogSize);
        //assert
        assertEquals(itemCatalogSize, generatedEntries.size());
        for (ShopEntryDto entry : generatedEntries) {
            assertEquals(0, entry.itemCount());
        }
    }

    /* Valid & invalid */

    @ParameterizedTest
    @CsvSource({
            "3, 0, 3",
            "3, 1, 4",
            "3, 25, 4",
            "3, 50, 5",
            "4, 50, 6",
            "3, 100, 6"
    })
    void generateForShop_returnsExpectedTotalCountForConfiguredRate(
            int itemCatalogSize, int invalidRatePercent, int expectedTotalCount
    ) {
        int maxStockQuantity = 100;
        ShopEntryGenerator generator = new ShopEntryGenerator(invalidRatePercent, maxStockQuantity);
        int shopId = 3;
        int shopCount = 5;
        //act
        List<ShopEntryDto> generatedEntries = generator.generateForShop(shopId, shopCount, itemCatalogSize);
        //assert
        assertEquals(expectedTotalCount, generatedEntries.size());
    }

    @Test
    void generateForShop_setsItemIdToZeroAndKeepsOtherFieldsValid() {
        //arrange
        int invalidRatePercent = 100;
        int maxStockQuantity = 0;
        Random rand = mock(Random.class);
        ShopEntryGenerator generator = new ShopEntryGenerator(invalidRatePercent, maxStockQuantity, rand);

        //3 because algorithm uses 0,1,2 to determine which of 3 fields to make out of valid range
        when(rand.nextInt(3)).thenReturn(0);  //0 means itemId will be invalid in all iterations

        int shopId = 3;
        int shopCount = 5;
        int itemCatalogSize = 1;
        //act
        List<ShopEntryDto> generatedEntries = generator.generateForShop(shopId, shopCount, itemCatalogSize);
        //assert
        assertEquals(2, generatedEntries.size());
        assertTrue(generatedEntries.contains(new ShopEntryDto(1, shopId, 0)));
        assertTrue(generatedEntries.contains(new ShopEntryDto(0, shopId, 0))); //invalid itemid=0
    }

    @Test
    void generateForShop_setsShopIdToZeroAndKeepsOtherFieldsValid() {
        //arrange
        int invalidRatePercent = 100;
        int maxStockQuantity = 0;
        Random rand = mock(Random.class);
        ShopEntryGenerator generator = new ShopEntryGenerator(invalidRatePercent, maxStockQuantity, rand);

        //3 because algorithm uses 0,1,2 to determine which of 3 fields to make out of valid range
        when(rand.nextInt(3)).thenReturn(1);  //1 means shopId will be invalid in all iterations

        int shopId = 3;
        int shopCount = 5;
        int itemCatalogSize = 1;
        //act
        List<ShopEntryDto> generatedEntries = generator.generateForShop(shopId, shopCount, itemCatalogSize);
        //assert
        assertEquals(2, generatedEntries.size());
        assertTrue(generatedEntries.contains(new ShopEntryDto(1, shopId, 0)));
        assertTrue(generatedEntries.contains(new ShopEntryDto(1, 0, 0))); //invalid shopId=0
    }

    @Test
    void generateForShop_setsItemCountToMinusOneAndKeepsOtherFieldsValid() {
        //arrange
        int invalidRatePercent = 100;
        int maxStockQuantity = 0;
        Random rand = mock(Random.class);
        ShopEntryGenerator generator = new ShopEntryGenerator(invalidRatePercent, maxStockQuantity, rand);

        //3 because algorithm uses 0,1,2 to determine which of 3 fields to make out of valid range
        when(rand.nextInt(3)).thenReturn(2);  //2 means itemCount will be invalid in all iterations

        int shopId = 3;
        int shopCount = 5;
        int itemCatalogSize = 1;
        //act
        List<ShopEntryDto> generatedEntries = generator.generateForShop(shopId, shopCount, itemCatalogSize);
        //assert
        assertEquals(2, generatedEntries.size());
        assertTrue(generatedEntries.contains(new ShopEntryDto(1, shopId, 0)));
        assertTrue(generatedEntries.contains(new ShopEntryDto(1, shopId, -1))); //invalid itemCount=-1
    }
    /*  Arrangement of invalid entries */
    static Stream<Arguments> invalidEntryArrangementCases() {
        /*itemCount values: 0 = valid, -1 = invalid */
        return Stream.of(
                //only true
                Arguments.of(
                        3, //itemCatalogSize
                        1, //invalidRatePercent
                        List.of(true), //generator decision (mock) for invalid entry
                        List.of(INVALID, VALID, VALID, VALID) //expected entries in order of generation
                ),
                Arguments.of(
                        3, //itemCatalogSize
                        50, //invalidRatePercent
                        List.of(true, true), //generator decision (mock) for invalid entry
                        List.of(INVALID, VALID, INVALID, VALID, VALID) //expected entries in order of generation
                ),
                Arguments.of(
                        3, //itemCatalogSize
                        100, //invalidRatePercent
                        List.of(true, true, true), //generator decision (mock) for invalid entry
                        List.of(INVALID, VALID, INVALID, VALID, INVALID, VALID) //expected entries in order of generation
                ),
                //true and/or false
                Arguments.of(
                        3, //itemCatalogSize
                        50, //invalidRatePercent
                        List.of(false, true, false), //generator decision (mock) for invalid entry
                        List.of(VALID, INVALID, VALID, VALID, INVALID) //expected entries in order of generation
                ),
                Arguments.of(
                        3, //itemCatalogSize
                        1, //invalidRatePercent
                        List.of(false, true), //generator decision (mock) for invalid entry
                        List.of(VALID, INVALID, VALID, VALID) //expected entries in order of generation
                ),
                Arguments.of(
                        3, //itemCatalogSize
                        100, //invalidRatePercent
                        List.of(false, false, false), //generator decision (mock) for invalid entry
                        List.of(VALID, VALID, VALID, INVALID, INVALID, INVALID) //expected entries in order of generation
                )
        );
    }
    @ParameterizedTest
    @MethodSource("invalidEntryArrangementCases")
    void generateForShop_arrangesInvalidEntriesAccordingToRandomDecisions(
            int itemCatalogSize, int invalidRatePercent, List<Boolean> generatorDecisions, List<Integer> expectedItemCounts
    ){
        //arrange
        int maxStockQuantity = 0;
        Random rand = mock(Random.class);
        ShopEntryGenerator generator = new ShopEntryGenerator(invalidRatePercent, maxStockQuantity, rand);

        //3 because algorithm uses 0,1,2 to determine which of 3 fields to make out of valid range
        when(rand.nextInt(3)).thenReturn(2);  //2 means itemCount will be invalid in all iterations
        // Mock the random boolean decisions to generate invalid entry before valid one in each iteration
        var decisions = generatorDecisions.iterator();
        when(rand.nextBoolean()).thenAnswer(invocation -> decisions.next());

        int shopId = 3;
        int shopCount = 5;
        //act
        List<ShopEntryDto> generatedEntries = generator.generateForShop(shopId, shopCount, itemCatalogSize);
        //assert
        assertEquals(expectedItemCounts.size(), generatedEntries.size());
        /*itemCount values: 0 = valid, -1 = invalid */
        int itemIdCounter = 1;
        for (int i = 0; i < expectedItemCounts.size(); i++) {
            //main assert - to check if valid/invalid arrangement is as expected
            assertEquals(expectedItemCounts.get(i).intValue(), generatedEntries.get(i).itemCount());
            //additional assert - to check if valid entries have correct itemId and shopId
            if (generatedEntries.get(i).itemCount() == VALID) {
                assertEquals(itemIdCounter++, generatedEntries.get(i).itemId());
                assertEquals(shopId, generatedEntries.get(i).shopId());
            }
        }
    }

    @ParameterizedTest
    @CsvSource({
            "0, 10",
            "50, 15",
            "100, 20"
    })
    void generateForShop_supportsMaxIntegerStockQuantity(int invalidRatePercent, int expectedEntriesCount) {
        int maxStockQuantity = Integer.MAX_VALUE;
        ShopEntryGenerator generator = new ShopEntryGenerator(invalidRatePercent, maxStockQuantity);
        int shopId = 3;
        int shopCount = 5;
        int itemCatalogSize = 10;
        //act
        List<ShopEntryDto> generatedEntries = generator.generateForShop(shopId, shopCount, itemCatalogSize);
        //assert
        assertEquals(expectedEntriesCount, generatedEntries.size());
        //if doesn't throw exception, it means that the generator can handle max integer stock quantity without overflow
    }





}