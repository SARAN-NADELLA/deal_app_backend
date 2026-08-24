package com.deals_app.demo.shops;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping
public class shopController {

    @Autowired
    ShopService service;
    @PostMapping("/shops")
    public ResponseEntity<List<shops>> addShops(@RequestBody List<shops> shopsList){
        return new ResponseEntity<>(service.addShops(shopsList), HttpStatus.CREATED);
    }

    @GetMapping("/shops")
    public ResponseEntity<List<shops>> getAllShops(){
        return new ResponseEntity<>(service.getAllShops(),HttpStatus.OK);
    }

}
