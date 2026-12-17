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
    public ResponseEntity<List<shops>> addShops(
            @RequestHeader(value="X-Import-Token", required=false) String token,
            @RequestBody List<shops> shopsList){
        com.deals_app.demo.config.ImportAccess.check(token);
        return new ResponseEntity<>(service.addShops(shopsList), HttpStatus.CREATED);
    }

    @GetMapping("/shops")
    public ResponseEntity<List<shops>> getAllShops(){
        return new ResponseEntity<>(service.getAllShops(),HttpStatus.OK);
    }

    @GetMapping("/shops/cities")
    public List<String> merchantCities() {
        return service.merchantCities();
    }
}
