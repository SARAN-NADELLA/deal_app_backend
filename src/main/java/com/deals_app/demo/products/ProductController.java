package com.deals_app.demo.products;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/products")
public class ProductController {

    @Autowired
    private ProductService service;

    @PostMapping
    public ResponseEntity<List<products>> addProducts(
            @RequestHeader(value="X-Import-Token", required=false) String token,
            
            @RequestBody List<products> prod) {
        com.deals_app.demo.config.ImportAccess.check(token);

        return new ResponseEntity<>(
                service.addProducts(prod),
                HttpStatus.CREATED
        );
    }

    @GetMapping
    public ResponseEntity<List<products>> getAllProducts() {
        return ResponseEntity.ok(service.getAllProducts());
    }
}