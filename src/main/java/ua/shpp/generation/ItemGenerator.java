package ua.shpp.generation;

import java.util.Random;

public class ItemGenerator {

    private final Random random;
    private final int invalidRatePercent;

    public ItemGenerator (int invalidRatePercent) {
        this(invalidRatePercent, new Random());
    }

    public ItemGenerator(int invalidRatePercent, Random random) {
        this.invalidRatePercent = invalidRatePercent;
        this.random = random;
    }

    public String generateItemName(int position) {
        return shouldCorrupt() ? corruptItem(position) : "Item %d".formatted(position);
    }

    private boolean shouldCorrupt() {
        return invalidRatePercent > random.nextInt(100);
    }

    private String corruptItem(int position) {
        return switch (random.nextInt(4)) {
            case 0 -> ""; // @NotBlank
            case 1 -> "I"; // @Size(min = 3)
            case 2 -> "invalid Item %d".formatted(position); // @Pattern(regexp = "^\\p{Lu}.*") - no leading capital
            case 3 -> "invalid Item"; // @Pattern(regexp = ".*[0-9]+.*") - no digits
            default -> throw new IllegalStateException();
        };
    }

}
