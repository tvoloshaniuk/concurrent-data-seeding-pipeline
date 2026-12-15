package ua.shpp;

import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import ua.shpp.config.AppConfig;
import ua.shpp.db.DbRepository;
import ua.shpp.utils.ResourceLoader;

import java.io.IOException;
import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.ExecutionException;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

class EpicenterSeedingServiceTest {
    private final DbRepository dbRepository = mock(DbRepository.class);

    /* happy path */
    /*  execute()*/
    @Test
    void execute_dropsTablesAndSeedsThem_whenRecreateSchemaTrue() throws InterruptedException, IOException, SQLException, ExecutionException {
        String itemType = "item type 1";
        when(dbRepository.batchInsertShopEntries(anyList()))
                .thenAnswer(invocation -> ((List<?>) invocation.getArgument(0)).size());
        when(dbRepository.findShopWithMaxItems(itemType)).thenReturn("shop address 1");

        new EpicenterSeedingService(config(true, false, itemType), dbRepository).execute();

        InOrder inOrder = inOrder(dbRepository);
        inOrder.verify(dbRepository).runDdl(ResourceLoader.readText("drop_all_tables.sql"));
        inOrder.verify(dbRepository).runDdl(ResourceLoader.readText("schema.sql"));
        inOrder.verify(dbRepository).batchInsertShops(anyList());
        inOrder.verify(dbRepository).batchInsertItemTypes(anyList());
        inOrder.verify(dbRepository).batchInsertItems(anyList());
        inOrder.verify(dbRepository, atLeastOnce()).batchInsertShopEntries(anyList());
    }
    @Test
    void execute_runsNoDdl_whenRecreateSchemaFalseAndRecreateIndexesFalse() throws InterruptedException, IOException, SQLException, ExecutionException {
        when(dbRepository.findShopWithMaxItems("item type 1")).thenReturn("shop address 1");
        new EpicenterSeedingService(config(false, false, "item type 1"), dbRepository).execute();
        verify(dbRepository, never()).runDdl(anyString());
        verify(dbRepository, never()).batchInsertShopEntries(anyList());
    }


    @Test
    void execute_searchesBeforeAndAfterIndexRebuild_whenRecreateIndexesTrue() throws InterruptedException, IOException, SQLException, ExecutionException {
        String itemType = "item type 1";
        String foundShopAddressMock = "shop address 1";
        when(dbRepository.findShopWithMaxItems(itemType)).thenReturn(foundShopAddressMock);

        new EpicenterSeedingService(config(false, true, itemType), dbRepository).execute();

        InOrder inOrder = inOrder(dbRepository);
        inOrder.verify(dbRepository).runDdl(ResourceLoader.readText("drop_post_load_indexes.sql"));
        inOrder.verify(dbRepository).findShopWithMaxItems(itemType);
        inOrder.verify(dbRepository).runDdl(ResourceLoader.readText("post_load_indexes.sql"));
        inOrder.verify(dbRepository).findShopWithMaxItems(itemType);
        verify(dbRepository, times(2)).findShopWithMaxItems(itemType);
    }
    /*  findAndLogTopShop */
    @Test
    void execute_searchesTopShopOnce_whenRecreateIndexesFalse() throws InterruptedException, IOException, SQLException, ExecutionException {
        String itemType = "item type 1";
        String foundShopAddressMock = "shop address 1";
        when(dbRepository.findShopWithMaxItems(itemType)).thenReturn(foundShopAddressMock);

        new EpicenterSeedingService(config(false, false, itemType), dbRepository).execute();

        verify(dbRepository).findShopWithMaxItems(itemType);
    }
    @Test
    void execute_throwsBeforeCreatingIndexes_whenNoShopFound() {
        String itemType = "item type 1";
        when(dbRepository.findShopWithMaxItems(itemType)).thenReturn(null);

        EpicenterSeedingService service = new EpicenterSeedingService(
                config(false, true, itemType), dbRepository
        );

        IllegalStateException exception = assertThrows(IllegalStateException.class, service::execute);

        assertTrue(exception.getMessage().contains(itemType));
        verify(dbRepository).findShopWithMaxItems(itemType);
        verify(dbRepository, never()).runDdl(ResourceLoader.readText("post_load_indexes.sql"));
    }

    /* edge cases, negative, etc */
    @Test
    void execute_throwsBeforeIndexRebuildAndSearch_whenItemTypeIsNotSearchable() throws SQLException {
        String itemType = "item type 1";
        when(dbRepository.isItemTypeSearchable(itemType)).thenReturn(false);

        EpicenterSeedingService service = new EpicenterSeedingService(
                config(false, true, itemType), dbRepository
        );

        IllegalStateException exception = assertThrows(IllegalStateException.class, service::execute);

        assertTrue(exception.getMessage().contains(itemType));
        verify(dbRepository).isItemTypeSearchable(itemType);
        verify(dbRepository, never()).runDdl(ResourceLoader.readText("drop_post_load_indexes.sql"));
        verify(dbRepository, never()).runDdl(ResourceLoader.readText("post_load_indexes.sql"));
        verify(dbRepository, never()).findShopWithMaxItems(anyString());
    }

    private AppConfig config(boolean recreateSchema, boolean recreateIndexes, String itemType) {
        return new AppConfig(
                "jdbc:unused",
                "u",
                "p",
                100,
                1,
                1,
                100,
                1140, // 57 shops * 20 item types from CSVs
                1,
                1,
                0,
                recreateSchema,
                recreateIndexes,
                itemType
        );
    }
}
