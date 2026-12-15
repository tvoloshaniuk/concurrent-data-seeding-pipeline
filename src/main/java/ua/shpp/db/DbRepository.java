package ua.shpp.db;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.shpp.dto.ItemDto;
import ua.shpp.dto.ItemTypeDto;
import ua.shpp.dto.ShopDto;
import ua.shpp.dto.ShopEntryDto;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Arrays;
import java.util.List;

public class DbRepository {
    private static final Logger log = LoggerFactory.getLogger(DbRepository.class);
    private final DataSource dataSource;

    public DbRepository(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public void runDdl(String sql) {
        try (
                Connection connection = dataSource.getConnection();
                Statement statement = connection.createStatement()
        ) {
            log.debug("DDL statement {} execute", sql);
            statement.execute(sql);
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    public void batchInsertShops(List<ShopDto> shops) throws SQLException {
        try (
                Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement("INSERT INTO Shop (name) VALUES (?)")
        ) {
            for (ShopDto shop : shops) {
                statement.setString(1, shop.address());
                statement.addBatch();
            }
            statement.executeBatch();
        }
    }

    public void batchInsertItemTypes(List<ItemTypeDto> itemTypes) throws SQLException {
        try (
                Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement("INSERT INTO ItemType (name) VALUES (?)")
        ) {
            for (ItemTypeDto itemType : itemTypes) {
                statement.setString(1, itemType.name());
                statement.addBatch();
            }
            statement.executeBatch();
        }
    }

    public void batchInsertItems(List<ItemDto> items) {
        try (
                Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "INSERT INTO Item (name, type_id) VALUES (?, ?) ON CONFLICT DO NOTHING")
        ) {
            for (ItemDto item : items) {
                statement.setString(1, item.name());
                statement.setInt(2, item.typeId());
                statement.addBatch();
            }
            countInserted(statement.executeBatch());
        } catch (SQLException e) {
            throw new RuntimeException(e); //todo Q: чи правильно що тут обгортати в RuntimeException?
        }
    }

    public int batchInsertShopEntries(List<ShopEntryDto> shopEntries) {
        try (
                Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement(
                        "INSERT INTO ShopEntry (item_id, shop_id, item_count) VALUES (?, ?, ?) ON CONFLICT DO NOTHING")
        ) {
            for (ShopEntryDto entry : shopEntries) {
                statement.setInt(1, entry.itemId());
                statement.setInt(2, entry.shopId());
                statement.setInt(3, entry.itemCount());
                statement.addBatch();
            }

            return countInserted(statement.executeBatch());
        } catch (SQLException e) {
            throw new RuntimeException(e);
        }
    }

    /**
     * Counts confirmed inserted rows (excludes conflicts and unknown row counts).
     */
    int countInserted(int[] results) {
        long skipped = Arrays.stream(results)
                .filter(result -> result == 0)
                .count();
        if (skipped > 0) {
            log.warn("Batch insertion skipped {} entries due to conflicts", skipped);
        }

        long unknown = Arrays.stream(results)
                .filter(result -> result == Statement.SUCCESS_NO_INFO)
                .count();
        if (unknown > 0) {
            log.warn("Batch insertion returned SUCCESS_NO_INFO ({}) for {} entries; "
                            + "the total includes only confirmed inserts and may be understated",
                    Statement.SUCCESS_NO_INFO, unknown);
        }

        return (int) Arrays.stream(results)
                .filter(result -> result == 1)
                .count();
    }

    public String findShopWithMaxItems(String s) {

        //todo ...
        return null;
    }

    public boolean isItemTypeSearchable(String itemType) throws SQLException {
        try (
                Connection connection = dataSource.getConnection();
                PreparedStatement statement = connection.prepareStatement("SELECT EXISTS(SELECT 1 FROM ItemType WHERE name = ?)")
        ) {
            // for (ItemTypeDto itemType : itemTypes) {
            //     statement.setString(1, itemType.name());
            //     statement.addBatch();
            // }
            // statement.executeBatch();
        }
        return false;
    }

    //todo shopntry

    // todo Q: чи правильно що в main batchInsertShops та batchInsertItemTypes це окремі методи якщо наповнення в них однакове і можна декомпозувати в один?
    // я не знаю. з одного боку так, для консистентності. бо методи бід кожну наступу окрему таблицю відрізнятимуться.
    //              а з іншого боку - ні. бо дублювання коду, який можна було б декомпозувати в один метод.
}
