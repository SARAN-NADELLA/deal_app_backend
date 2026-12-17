package com.deals_app.demo.shops;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import java.util.List;


@Service
public class ShopService {
    
    @Autowired
    private shopRepository repo;


    public List<shops> addShops(List<shops> shopsList) {
        return repo.saveAll(shopsList);
    }

    public List<shops> getAllShops() {
        return repo.findAll();
    }

    public List<String> merchantCities() {
        return repo.merchantCities();
    }
}
