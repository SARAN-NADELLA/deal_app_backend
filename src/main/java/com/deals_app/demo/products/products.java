package com.deals_app.demo.products;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Column;

@Entity
@Table(name = "products")
public class products {

    @Id
    private int id;

    private String name;

    @Column(length = 2000)
    private String description;

    private String category;
    private Double originalPrice;
    private Double discountPrice;

    @Column(length = 500)
    private String imageUrl;

    private Integer stock;
    private String shopname;

    @Column(length = 1000)
    private String shopdescription;

    @Column(length = 1000)
    private String address;

    private String city;
    private double latitude;
    private double longitude;
    private String shopcategory;
    private String shopimageUrl;
    private double rating;
    private double distance;

    // Empty constructor required by JPA
    public products() {
    }

    // Parameterized constructor
    public products(
            int id,
            String name,
            String description,
            String category,
            Double originalPrice,
            Double discountPrice,
            String imageUrl,
            Integer stock,
            String shopname,
            String shopdescription,
            String address,
            String city,
            double latitude,
            double longitude,
            String shopcategory,
            String shopimageUrl,
            double rating,
            double distance) {

        this.id = id;
        this.name = name;
        this.description = description;
        this.category = category;
        this.originalPrice = originalPrice;
        this.discountPrice = discountPrice;
        this.imageUrl = imageUrl;
        this.stock = stock;
        this.shopname = shopname;
        this.shopdescription = shopdescription;
        this.address = address;
        this.city = city;
        this.latitude = latitude;
        this.longitude = longitude;
        this.shopcategory = shopcategory;
        this.shopimageUrl = shopimageUrl;
        this.rating = rating;
        this.distance = distance;
    }

    // Getters and Setters

    public int getId() {
        return id;
    }

    public void setId(int id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public Double getOriginalPrice() {
        return originalPrice;
    }

    public void setOriginalPrice(Double originalPrice) {
        this.originalPrice = originalPrice;
    }

    public Double getDiscountPrice() {
        return discountPrice;
    }

    public void setDiscountPrice(Double discountPrice) {
        this.discountPrice = discountPrice;
    }

    public String getImageUrl() {
        return imageUrl;
    }

    public void setImageUrl(String imageUrl) {
        this.imageUrl = imageUrl;
    }

    public Integer getStock() {
        return stock;
    }

    public void setStock(Integer stock) {
        this.stock = stock;
    }

    public String getShopname() {
        return shopname;
    }

    public void setShopname(String shopname) {
        this.shopname = shopname;
    }

    public String getShopdescription() {
        return shopdescription;
    }

    public void setShopdescription(String shopdescription) {
        this.shopdescription = shopdescription;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public String getCity() {
        return city;
    }

    public void setCity(String city) {
        this.city = city;
    }

    public double getLatitude() {
        return latitude;
    }

    public void setLatitude(double latitude) {
        this.latitude = latitude;
    }

    public double getLongitude() {
        return longitude;
    }

    public void setLongitude(double longitude) {
        this.longitude = longitude;
    }

    public String getShopcategory() {
        return shopcategory;
    }

    public void setShopcategory(String shopcategory) {
        this.shopcategory = shopcategory;
    }

    public String getShopimageUrl() {
        return shopimageUrl;
    }

    public void setShopimageUrl(String shopimageUrl) {
        this.shopimageUrl = shopimageUrl;
    }

    public double getRating() {
        return rating;
    }

    public void setRating(double rating) {
        this.rating = rating;
    }

    public double getDistance() {
        return distance;
    }

    public void setDistance(double distance) {
        this.distance = distance;
    }
}