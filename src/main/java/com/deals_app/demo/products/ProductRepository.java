package com.deals_app.demo.products;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductRepository
        extends JpaRepository<products, Integer> {
}