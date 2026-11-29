package com.deals_app.demo.products;


import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;


@RestController
@RequestMapping
public class productController {
    @Autowired
    ProductService service;
    @Autowired MerchantFeed merchantFeed;

    @PostMapping(value="/products", headers="!Idempotency-Key")
    public ResponseEntity<List<products>> addProducts(@RequestBody List<products> prod){
        return new ResponseEntity<>(service.addProducts(prod),HttpStatus.CREATED);
    }

    @GetMapping("/products")
    public ResponseEntity<List<Object>> getAllProducts() throws Exception {
        return new ResponseEntity<>(merchantFeed.feed(service.getAllProducts()),HttpStatus.OK);
    }


}
