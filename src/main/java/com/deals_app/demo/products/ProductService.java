package com.deals_app.demo.products;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;


@Service
public class ProductService {

    @Autowired
    private ProductRepository repo;


    public List<products> addProducts(List<products> prod) {
        return repo.saveAll(prod);
    }

    public List<products> getAllProducts() {
        return repo.findAll();
    }
}
