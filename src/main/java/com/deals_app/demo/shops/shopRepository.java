package com.deals_app.demo.shops;

import org.springframework.data.jpa.repository.JpaRepository;

public interface shopRepository extends JpaRepository<shops,Integer> {

    @org.springframework.data.jpa.repository.Query(
        "select distinct lower(trim(s.city)) from shops s where s.city is not null and trim(s.city) <> '' order by lower(trim(s.city))")
    java.util.List<String> merchantCities();
}
