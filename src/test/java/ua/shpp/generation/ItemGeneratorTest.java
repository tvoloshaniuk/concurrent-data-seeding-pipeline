package ua.shpp.generation;


import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import ua.shpp.dto.ItemDto;
import ua.shpp.validation.DtoValidator;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ItemGeneratorTest {
    @ParameterizedTest
    @ValueSource(ints = {1, 10, Integer.MAX_VALUE})
    void generateItemName_returnsExpectedNameWhenCorruptionIsDisabled(int position) {
        ItemGenerator itemGenerator = new ItemGenerator(0);
        String name = itemGenerator.generateItemName(position);
        assertEquals("Item %d".formatted(position), name);
    }

    @ParameterizedTest
    @CsvSource({
            //empty
            "0, 1, ''",
            "0, 10, ''",
            "0, 2147483647, ''",
            //too short
            "1, 1, I",
            "1, 10, I",
            "1, 2147483647, I",
            //no leading capital
            "2, 1, invalid Item 1",
            "2, 10, invalid Item 10",
            "2, 2147483647, invalid Item 2147483647",
            //no digits
            "3, 1, invalid Item",
            "3, 10, invalid Item",
            "3, 2147483647, invalid Item"
    })
    void generateItemName_returnsInvalidNameForEachCorruptionVariant(
            int corruptionVariant, int position, String expectedName) {
        Random random = mock(Random.class);
        when(random.nextInt(100)).thenReturn(0);
        when(random.nextInt(4)).thenReturn(corruptionVariant);
        ItemGenerator itemGenerator = new ItemGenerator(99, random);

        String name = itemGenerator.generateItemName(position);

        assertEquals(expectedName, name);
        try (DtoValidator validator = new DtoValidator()) {
            assertFalse(validator.isValid(new ItemDto(name, 1)));
        }
    }
}
