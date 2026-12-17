package com.deals_app.demo.shops;

import jakarta.persistence.Entity;

import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.List;

@Entity
@Table(name = "Shops")
public class shops {
    @Id
    private int id;
    private String name;
    @jakarta.persistence.Column(length=1000)
    private String description;
    @jakarta.persistence.Column(length=1000)
    private String address;
    private String city;
    private double latitude;
    private double longitude;
    private String category;
    private String imageUrl;
    private double rating;
    private double distance;
    private String shop_email;
    private int shop_number;
    @jakarta.persistence.Column(length=16)
    private String publicPhone;

    public void updatePublicPhone(String phone) {
        publicPhone = phone.isEmpty() ? null : phone;
        shop_number = 0;
    }
    private String opening_time;
    private String closing_time;
    private String working_days;

    public shops(int id, String description, String name, String city, String address, double latitude, double longitude, String category, String imageUrl,double rating,double distance) {
        this.id = id;
        this.description = description;
        this.name = name;
        this.city = city;
        this.address = address;
        this.latitude = latitude;
        this.longitude = longitude;
        this.category = category;
        this.imageUrl = imageUrl;
        this.rating = rating;
        this.distance = distance;
    }

    public double getRating() {
        return rating;
    }

    public void setRating(double rating) {
        this.rating = rating;
    }

    public shops() {

    }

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

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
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

    @com.fasterxml.jackson.annotation.JsonProperty(value="shop_number", access=com.fasterxml.jackson.annotation.JsonProperty.Access.READ_ONLY)
    @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_NULL)
    public String getPublicShopNumber() {
        return publicPhone != null ? publicPhone : (shop_number > 0 ? Integer.toString(shop_number) : null);
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public String getImageUrl() {
        return imageUrl;
    }

    public void setImageUrl(String imageUrl) {
        this.imageUrl = imageUrl;
    }

    @com.fasterxml.jackson.annotation.JsonProperty("opening_time")
    public String getOpeningTime() { return opening_time; }
    public void setOpeningTime(String time) { this.opening_time = time; }

    @com.fasterxml.jackson.annotation.JsonProperty("closing_time")
    public String getClosingTime() { return closing_time; }
    public void setClosingTime(String time) { this.closing_time = time; }

    public double getDistance() {
        return distance;
    }

    public void setDistance(double distance) {
        this.distance = distance;
    }
}
