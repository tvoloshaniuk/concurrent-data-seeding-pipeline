package ua.shpp.generation;

import ua.shpp.dto.ShopEntryDto;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class ShopEntryGenerator {
    private final int invalidRatePercent;
    private final int maxStockQuantity;
    private final Random random;

    public ShopEntryGenerator(int invalidRatePercent, int maxStockQuantity) {
        this(invalidRatePercent, maxStockQuantity, new Random());
    }
    //Constructor for testing, allows injecting a Random instance
    public ShopEntryGenerator(int invalidRatePercent, int maxStockQuantity, Random random) {
        this.invalidRatePercent = invalidRatePercent;
        this.maxStockQuantity = maxStockQuantity;
        this.random = random;
    }

    public List<ShopEntryDto> generateForShop(int shopId, int shopCount, int itemCatalogSize) {
        if (shopId > shopCount) {
            throw new IllegalArgumentException("Shop ID cannot be greater than the total number of shops.");
        }
        List<ShopEntryDto> generatedEntries = new ArrayList<>();
        int invalidEntriesCount = (int) Math.ceil((double) itemCatalogSize * invalidRatePercent / 100);

        int invalidCounter = 0;
        for (int itemId = 1; itemId <= itemCatalogSize; itemId++) {
            int itemCount = genRandItemCount();
            //invalid
            if (invalidCounter < invalidEntriesCount && random.nextBoolean()) {
                generatedEntries.add(genRandInvalidShopEntry(itemId, shopId));
                invalidCounter++;
            }
            //valid
            generatedEntries.add(new ShopEntryDto(itemId, shopId, itemCount));
        }
        //remaining invalid entries if any
        if (invalidCounter < invalidEntriesCount) {
            for (int i = invalidCounter; i < invalidEntriesCount; i++) {
                generatedEntries.add(genRandInvalidShopEntry(itemCatalogSize, shopId));
            }
        }
        return generatedEntries;
    }

    private int genRandItemCount() {
        return (int) random.nextLong((long) maxStockQuantity + 1);
    }

    private ShopEntryDto genRandInvalidShopEntry(int itemId, int shopId) {
        int fieldToCorrupt = random.nextInt(3);
        int itemCount = genRandItemCount();
        return switch (fieldToCorrupt) {
            case 0 -> new ShopEntryDto(0, shopId, itemCount);
            case 1 -> new ShopEntryDto(itemId, 0, itemCount);
            default -> new ShopEntryDto(itemId, shopId, -1);
            //todo Q: The call to 'ShopEntryDto' always fails as an argument is out of bound
        };
    }

}