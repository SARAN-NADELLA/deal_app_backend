package com.deals_app.demo.offers;


import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;


@RestController
@RequestMapping
public class OfferController {
    @Autowired
    OfferService service;
    @Autowired java.util.Optional<SqlMerchantOffers> sqlOffers;
    @Autowired java.util.Optional<MerchantFeed> merchantFeed;

    @PostMapping(value="/offers", headers="!Idempotency-Key")
    public ResponseEntity<List<Offers>> addOffers(
            @RequestHeader(value="X-Import-Token", required=false) String token,
            @RequestBody List<Offers> prod){
        com.deals_app.demo.config.ImportAccess.check(token);
        return new ResponseEntity<>(service.addOffers(prod),HttpStatus.CREATED);
    }

    private static String cityOf(Object row) {
        if (row instanceof Offers offer) return offer.getCity();
        if (row instanceof java.util.Map<?, ?> map && map.get("city") instanceof String city) return city;
        return null;
    }

    @GetMapping("/offers/cities")
    public List<String> cities() throws Exception {
        var cities = new java.util.TreeSet<String>(String.CASE_INSENSITIVE_ORDER);
        cities.addAll(service.cities());
        if (merchantFeed.isPresent()) {
            for (Object row : merchantFeed.get().feed(List.of())) {
                String city = cityOf(row);
                if (city != null && !city.isBlank()) cities.add(city.strip());
            }
        }
        return List.copyOf(cities);
    }

    @GetMapping("/offers")
    public ResponseEntity<List<Object>> getAllOffers(
            @RequestParam(name = "city", required = false) String city) throws Exception {
        // Keep the unfiltered contract for older clients. An explicit blank never means all.
        if (city != null && city.isBlank()) return ResponseEntity.ok(List.of());
        var rows = city == null ? service.getAllOffers() : service.inCity(city.strip());
        List<Object> result = merchantFeed.isPresent()
                ? merchantFeed.get().feed(rows) : new java.util.ArrayList<>(rows);
        if (city != null) {
            result.removeIf(row -> {
                String value = cityOf(row);
                return value == null || !city.strip().equalsIgnoreCase(value.strip());
            });
        }
        var now=java.time.ZonedDateTime.now(OfferScheduler.INDIA);
        result.removeIf(row -> !OfferScheduler.active(row,now));
        sqlOffers.ifPresent(sql -> sql.includeComboProducts(result));
        return ResponseEntity.ok(result);
    }
}
