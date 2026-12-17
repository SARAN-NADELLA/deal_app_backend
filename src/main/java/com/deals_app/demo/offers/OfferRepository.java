package com.deals_app.demo.offers;


import org.springframework.data.jpa.repository.JpaRepository;


public interface OfferRepository extends JpaRepository<Offers,Integer> {
    @org.springframework.data.jpa.repository.Query(
        "select o from Offers o where lower(trim(o.city)) = lower(trim(:city))")
    java.util.List<Offers> inCity(@org.springframework.data.repository.query.Param("city") String city);

    @org.springframework.data.jpa.repository.Query(
        "select distinct trim(o.city) from Offers o where o.city is not null and trim(o.city) <> ''")
    java.util.List<String> cities();



}
