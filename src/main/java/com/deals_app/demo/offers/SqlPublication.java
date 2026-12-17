package com.deals_app.demo.offers;

import jakarta.persistence.*;

@Entity
@Table(uniqueConstraints=@UniqueConstraint(columnNames={"merchant_uid","request_key"}))
class SqlPublication {
    @Id int id;
    @Column(name="merchant_uid",nullable=false,length=128) String uid;
    @Column(name="request_key",nullable=false,length=128) String requestKey;
    String offerType;
    boolean individual;
    @Lob String details;
    @Column(columnDefinition="MEDIUMTEXT") String offerPhoto;
    @Column(columnDefinition="MEDIUMTEXT") String shopPhoto;
    long createdAt;
    long updatedAt;
}

@Entity
class SqlMerchantShop {
    @Id @Column(length=128) String uid;
    @Column(nullable=false,unique=true) int shopId;
    @Column(columnDefinition="MEDIUMTEXT") String photo;
}

@Entity
class SqlOfferNotice {
    @Id @Column(length=150) String id;
    @Column(nullable=false,length=128) String uid;
    String title;
    String body;
    String kind;
    boolean seen;
    long createdAt;
    long expiresAt;
}
