package com.deals_app.demo.offers;

import jakarta.persistence.*;
import com.deals_app.demo.products.products;
import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@MappedSuperclass
abstract class ItemEngagement {
    @Id @Column(length=48) String engagementKey;
    boolean viewed;
    boolean liked;
    long revision;
}

@Entity
@Table(name="product_engagement", indexes=@Index(columnList="product_id"))
class ProductEngagement extends ItemEngagement {
    @ManyToOne(optional=false,fetch=FetchType.LAZY)
    @JoinColumn(name="product_id",nullable=false)
    @OnDelete(action=OnDeleteAction.CASCADE)
    products product;
}

@Entity
@Table(name="offer_engagement", indexes=@Index(columnList="offer_id"))
class OfferEngagement extends ItemEngagement {
    @ManyToOne(optional=false,fetch=FetchType.LAZY)
    @JoinColumn(name="offer_id",nullable=false)
    @OnDelete(action=OnDeleteAction.CASCADE)
    Offers offer;
}

@Entity
@Table(name="store_engagement", indexes=@Index(columnList="shop_id"))
class StoreEngagement extends ItemEngagement {
    @ManyToOne(optional=false,fetch=FetchType.LAZY)
    @JoinColumn(name="shop_id",nullable=false)
    @OnDelete(action=OnDeleteAction.CASCADE)
    com.deals_app.demo.shops.shops shop;
}

@RestController
class OfferEngagementController {
    private final EntityManager db;
    OfferEngagementController(EntityManager db) { this.db = db; }

    record State(String visitor, Boolean viewed, Boolean liked, Long revision) {}

    @PutMapping("/{kind:offers|products|shops}/{id}/engagement")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Transactional
    public void recordState(@PathVariable String kind, @PathVariable int id, @RequestBody State state) {
        if (id <= 0 || state.visitor()==null || !state.visitor().matches("[a-f0-9]{32}")
                || state.viewed()==null || state.liked()==null || state.revision()==null || state.revision()<1)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        // Lock the parent so two first events cannot insert the same key.
        String key=id+"-"+state.visitor();
        ItemEngagement entry;
        if(kind.equals("shops")) {
            var shop=db.find(com.deals_app.demo.shops.shops.class,id,LockModeType.PESSIMISTIC_WRITE);
            if(shop==null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
            var row=db.find(StoreEngagement.class,key);
            if(row==null) {
                row=new StoreEngagement();
                row.engagementKey=key;
                row.shop=shop;
                db.persist(row);
            }
            entry=row;
        } else if(kind.equals("products")) {
            var product=db.find(products.class,id,LockModeType.PESSIMISTIC_WRITE);
            if(product==null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
            var row=db.find(ProductEngagement.class,key);
            if(row==null) {
                row=new ProductEngagement();
                row.engagementKey=key;
                row.product=product;
                db.persist(row);
            }
            entry=row;
        } else {
            var offer=db.find(Offers.class,id,LockModeType.PESSIMISTIC_WRITE);
            if(offer==null) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
            var row=db.find(OfferEngagement.class,key);
            if(row==null) {
                row=new OfferEngagement();
                row.engagementKey=key;
                row.offer=offer;
                db.persist(row);
            }
            entry=row;
        }
        if(state.revision()<=entry.revision) return;
        entry.viewed |= state.viewed();
        entry.liked=state.liked();
        entry.revision=state.revision();
    }
}
