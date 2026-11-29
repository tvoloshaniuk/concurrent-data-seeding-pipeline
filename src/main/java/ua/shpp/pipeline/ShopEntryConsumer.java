package ua.shpp.pipeline;

import ua.shpp.db.DbRepository;
import ua.shpp.dto.ShopEntryDto;
import ua.shpp.validation.DtoValidator;

import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.Callable;

public class ShopEntryConsumer implements Callable<Integer> {
    private final DbRepository dbRepository;
    public ShopEntryConsumer (DtoValidator validator, BlockingQueue<List<ShopEntryDto>> queue, List<ShopEntryDto> poisonPill, DbRepository dbRepository) {
        this.dbRepository = dbRepository;

    }
    @Override
    public Integer call() throws Exception {

        return null;
    }

}
