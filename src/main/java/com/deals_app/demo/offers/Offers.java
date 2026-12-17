package com.deals_app.demo.offers;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDate;

@Entity
@Table(name = "Offers")
public class Offers {

    @Id
    private int id;

    private int shopId;

    private String name;
    @jakarta.persistence.Column(length=2000)
    private String description;
    private String category;

    private Double originalPrice;
    private Double discountPrice;
    @jakarta.persistence.Column(length=500)
    private String offer;

    @jakarta.persistence.Transient
    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_EMPTY)
    public String includedProducts;

    private String imageUrl;

    private Integer stock;

    private LocalDate startDate;
    private LocalDate endDate;
    private java.time.LocalTime endTime;
    public java.time.LocalTime getEndTime(){return endTime;}
    public void setEndTime(java.time.LocalTime endTime){this.endTime=endTime;}
    private String shopname;
    @jakarta.persistence.Column(length=1000)
    private String shopdescription;
    @jakarta.persistence.Column(length=1000)
    private String address;
    private String city;
    private double latitude;
    private double longitude;
    private String shopcategory;
    private String shopimageUrl;
    private double rating;
    private double distance;


    public Offers(int id, int shopId, String name, String description, String category, Double originalPrice, Double discountPrice, String  offer, String imageUrl, Integer stock, LocalDate startDate, LocalDate endDate, String shopname, String shopdescription, String address, String city, double latitude, double longitude, String shopcategory, String shopimageUrl, double rating, double distance) {
        this.id = id;
        this.shopId = shopId;
        this.name = name;
        this.description = description;
        this.category = category;
        this.originalPrice = originalPrice;
        this.discountPrice = discountPrice;
        this.offer = offer;
        this.imageUrl = imageUrl;
        this.stock = stock;
        this.startDate = startDate;
        this.endDate = endDate;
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


    // Default constructor
    public Offers() {
    }

    // Getters and Setters

    public int getId() {
        return id;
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

    public void setId(int id) {
        this.id = id;
    }

    public int getShopId() {
        return shopId;
    }

    public void setShopId(int shopId) {
        this.shopId = shopId;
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

    public String getOffer() {
        return offer;
    }

    public void setOffer(String  offer) {
        this.offer = offer;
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

    public LocalDate getStartDate() {
        return startDate;
    }

    public void setStartDate(LocalDate startDate) {
        this.startDate = startDate;
    }

    public LocalDate getEndDate() {
        return endDate;
    }

    public void setEndDate(LocalDate endDate) {
        this.endDate = endDate;
    }
}
