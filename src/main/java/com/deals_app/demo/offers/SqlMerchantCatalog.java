package com.deals_app.demo.offers;

import com.deals_app.demo.products.products;
import com.deals_app.demo.shops.shops;
import jakarta.persistence.*;
import java.util.*;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.*;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import static com.deals_app.demo.offers.OfferTerms.*;
import static com.deals_app.demo.offers.SqlMerchantOffers.*;

@RestController
@ConditionalOnProperty(name="merchant.store",havingValue="sql",matchIfMissing=true)
@CrossOrigin(origins={"${merchant.origin:https://hyperlocal-deals-merchant-v2.upliftingpine17.chatgpt.site}","https://findmydeal-merchant.web.app","http://localhost:5173","http://127.0.0.1:5173"},allowPrivateNetwork="true")
class SqlMerchantCatalog {
    private final EntityManager db;
    private final TransactionTemplate tx;
    private final RegisteredMerchant session;
    private final SqlMerchantOffers merchant;
    private final OfferTerms terms;

    SqlMerchantCatalog(EntityManager db, TransactionTemplate tx, RegisteredMerchant session,
                       SqlMerchantOffers merchant, OfferTerms terms) {
        this.db=db; this.tx=tx; this.session=session; this.merchant=merchant; this.terms=terms;
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<?> problem(ResponseStatusException error) { return merchant.problem(error); }

    @com.fasterxml.jackson.annotation.JsonIgnoreProperties(ignoreUnknown=true)
    record Draft(String name, String brand, String description, String category, Double originalPrice,
                 Double discountPrice, String imageUrl, Integer stock) {}
    record Availability(Integer stock) {}

    @PostMapping(value="/products",headers={"Idempotency-Key","X-Merchant-Product=1"})
    @ResponseStatus(HttpStatus.CREATED)
    products create(@RequestHeader("Authorization") String header, @RequestHeader("Idempotency-Key") String key,
                    @RequestBody Draft draft) throws Exception {
        return save(header,key,draft,false);
    }

    @PutMapping("/merchant/products/{key}")
    products update(@RequestHeader("Authorization") String header, @PathVariable String key,
                    @RequestBody Draft draft) throws Exception {
        return save(header,key,draft,true);
    }

    private products save(String header, String key, Draft draft, boolean edit) throws Exception {
        if (!key.matches("[A-Za-z0-9_-]{1,128}")) throw invalid("Invalid product request.");
        String uid=session.uid(header,true);
        String name=text(draft.name(),120,"product name"), brand=text(draft.brand(),80,"brand");
        String description=text(draft.description(),2000,"description");
        if (!terms.catalog.categories().contains(draft.category())) throw invalid("Select a product category.");
        checkStock(draft.stock());
        Double original=draft.originalPrice(), discount=draft.discountPrice();
        if (badPrice(original)||badPrice(discount)||(original!=null&&discount!=null&&discount>original))
            throw invalid("Check the original and discounted prices.");
        String photo=draft.imageUrl()==null?null:MerchantFeed.image(draft.imageUrl());
        JsonNode profile=session.profile(uid,header);
        String shopPhoto=session.photo(profile,uid,header);
        synchronized (merchant) {
            return tx.execute(status -> {
                var meta=find(uid,key);
                if(meta!=null&&!edit) return product(meta);
                if(meta==null) {
                    if(edit) throw missing();
                    if(photo==null) throw invalid("Choose a product image.");
                    meta=new PublishedProduct();
                    do { meta.id=merchant.candidate(); } while(db.find(products.class,meta.id)!=null||db.find(PublishedProduct.class,meta.id)!=null);
                    meta.uid=uid; meta.requestKey=key; meta.createdAt=System.currentTimeMillis();
                    db.persist(meta);
                }
                if(photo!=null) meta.photo=photo;
                meta.brand=brand; meta.updatedAt=System.currentTimeMillis();
                var shop=syncShop(uid,profile,shopPhoto);
                var item=new products(meta.id,name,description,draft.category(),original,discount,
                        merchant.base+"/merchant/media/products/"+meta.id+version(meta.photo),draft.stock(),shop.getName(),shop.getDescription(),
                        shop.getAddress(),shop.getCity(),shop.getLatitude(),shop.getLongitude(),shop.getCategory(),
                        shop.getImageUrl(),shop.getRating(),shop.getDistance());
                if(edit) db.merge(item); else db.persist(item);
                return item;
            });
        }
    }

    record ShopContact(String phone) {}
    @PostMapping("/merchant/shop-profile")
    Map<String,Integer> publishShop(@RequestHeader("Authorization") String header, @RequestBody(required=false) ShopContact contact) throws Exception {
        String phone = contact == null ? null : contact.phone();
        if (phone == null || !phone.matches("[+]?[0-9]{7,15}"))
            throw invalid("Enter a valid shop phone number.");
        String uid=session.uid(header,false);
        JsonNode profile=session.profile(uid,header);
        String photo=session.photo(profile,uid,header);
        synchronized (merchant) {
            return tx.execute(status -> {
                var shop=syncShop(uid,profile,photo);
                shop.updatePublicPhone(phone);
                for(var meta : owned(uid)) {
                    var item=db.find(products.class,meta.id);
                    if(item==null) continue;
                    item.setShopname(shop.getName()); item.setShopdescription(shop.getDescription());
                    item.setAddress(shop.getAddress()); item.setCity(shop.getCity());
                    item.setLatitude(shop.getLatitude()); item.setLongitude(shop.getLongitude());
                    item.setShopcategory(shop.getCategory()); item.setShopimageUrl(shop.getImageUrl());
                }
                for(var offer : db.createQuery("from Offers where shopId=:id and id in (select id from SqlPublication where uid=:uid)",Offers.class)
                        .setParameter("id",shop.getId()).setParameter("uid",uid).getResultList()) {
                    offer.setShopname(shop.getName()); offer.setShopdescription(shop.getDescription());
                    offer.setAddress(shop.getAddress()); offer.setCity(shop.getCity());
                    offer.setLatitude(shop.getLatitude()); offer.setLongitude(shop.getLongitude());
                    offer.setShopcategory(shop.getCategory()); offer.setShopimageUrl(shop.getImageUrl());
                }
                return Map.of("shopId",shop.getId());
            });
        }
    }

    private shops syncShop(String uid, JsonNode profile, String photo) {
        int id=merchant.shopId(uid,profile);
        var registration=db.find(SqlMerchantShop.class,uid);
        registration.photo=photo;
        var row=db.find(shops.class,id);
        if(row==null) { row=new shops(); row.setId(id); db.persist(row); }
        row.setName(field(profile,"name")); row.setDescription(field(profile,"description"));
        row.setAddress(field(profile,"address")); row.setCity(field(profile,"city"));
        row.setLatitude(coordinate(profile,"latitude",90)); row.setLongitude(coordinate(profile,"longitude",180));
        row.setCategory(field(profile,"category"));
        row.setImageUrl(merchant.base+"/merchant/media/shops/"+id+version(photo));
        row.setOpeningTime(field(profile,"openingTime"));
        row.setClosingTime(field(profile,"closingTime"));
        row.setRating(terms.catalog.rating()); row.setDistance(terms.catalog.distance());
        return row;
    }

    @GetMapping("/merchant/products")
    List<Map<String,Object>> list(@RequestHeader("Authorization") String header) {
        String uid=session.uid(header,true);
        return tx.execute(status -> {
            List<Map<String,Object>> result=new ArrayList<>();
            Map<Integer,Object[]> metrics=new HashMap<>();
            for(var counts:db.createQuery("""
                    select e.product.id, sum(case when e.viewed=true then 1 else 0 end),
                           sum(case when e.liked=true then 1 else 0 end)
                    from ProductEngagement e where e.product.id in
                       (select p.id from PublishedProduct p where p.uid=:uid)
                    group by e.product.id
                    """,Object[].class).setParameter("uid",uid).getResultList())
                metrics.put((Integer)counts[0],counts);
            for(var meta : owned(uid)) {
                var row=db.find(products.class,meta.id);
                if(row==null) continue;
                Map<String,Object> item=new HashMap<>();
                item.put("id",meta.requestKey); item.put("publishedId",meta.id);
                var counts=metrics.get(meta.id);
                item.put("views",counts==null?0L:counts[1]);
                item.put("likes",counts==null?0L:counts[2]);
                item.put("brand",meta.brand); item.put("name",row.getName()); item.put("description",row.getDescription());
                item.put("category",row.getCategory()); item.put("imageUrl",row.getImageUrl());
                item.put("originalPrice",row.getOriginalPrice()); item.put("discountPrice",row.getDiscountPrice());
                item.put("stock",row.getStock()); item.put("inStock",!Integer.valueOf(0).equals(row.getStock()));
                item.put("createdAt",meta.createdAt); item.put("updatedAt",meta.updatedAt);
                result.add(item);
            }
            return result;
        });
    }

    @PatchMapping("/merchant/products/{key}")
    void stock(@RequestHeader("Authorization") String header, @PathVariable String key, @RequestBody Availability draft) {
        String uid=session.uid(header,true);
        checkStock(draft.stock());
        synchronized(merchant) {
            tx.executeWithoutResult(status -> {
                var meta=find(uid,key);
                product(meta).setStock(draft.stock());
                meta.updatedAt=System.currentTimeMillis();
            });
        }
    }

    @DeleteMapping("/merchant/products/{key}")
    void delete(@RequestHeader("Authorization") String header, @PathVariable String key) {
        String uid=session.uid(header,true);
        synchronized(merchant) {
            tx.executeWithoutResult(status -> {
                var meta=find(uid,key);
                if(meta==null) return;
                db.remove(product(meta));
                db.remove(meta);
            });
        }
    }

    @GetMapping("/merchant/media/products/{id}")
    ResponseEntity<byte[]> productImage(@PathVariable int id) {
        var meta=db.find(PublishedProduct.class,id);
        return image(meta==null?null:meta.photo);
    }

    @GetMapping("/merchant/media/shops/{id}")
    ResponseEntity<byte[]> shopImage(@PathVariable int id) {
        var photos=db.createQuery("select photo from SqlMerchantShop where shopId=:id",String.class)
                .setParameter("id",id).getResultList();
        return image(photos.isEmpty()?null:photos.getFirst());
    }

    private static ResponseEntity<byte[]> image(String value) {
        if(value==null) return ResponseEntity.notFound().build();
        return ResponseEntity.ok().cacheControl(CacheControl.noCache())
                .contentType(MediaType.parseMediaType(value.substring(5,value.indexOf(';'))))
                .body(Base64.getDecoder().decode(value.substring(value.indexOf(',')+1)));
    }
    private static String version(String photo) { return "?v="+Integer.toUnsignedString(photo.hashCode(),16); }
    private List<PublishedProduct> owned(String uid) {
        return db.createQuery("from PublishedProduct where uid=:uid",PublishedProduct.class)
                .setParameter("uid",uid).getResultList();
    }
    private PublishedProduct find(String uid, String key) {
        return db.createQuery("from PublishedProduct where uid=:uid and requestKey=:key",PublishedProduct.class)
                .setParameter("uid",uid).setParameter("key",key).getResultStream().findFirst().orElse(null);
    }
    private products product(PublishedProduct meta) {
        var row=meta==null?null:db.find(products.class,meta.id);
        if(row==null) throw missing();
        return row;
    }
    private static ResponseStatusException missing() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND,"This product is no longer in your catalog.");
    }
    private static boolean badPrice(Double price) { return price!=null&&(!Double.isFinite(price)||price<0); }
    private static void checkStock(Integer stock) {
        if(stock!=null&&stock<0) throw invalid("Stock must be a non-negative whole number.");
    }
}

@Entity
@Table(uniqueConstraints=@UniqueConstraint(columnNames={"merchant_uid","request_key"}))
class PublishedProduct {
    @Id int id;
    @Column(name="merchant_uid",nullable=false,length=128) String uid;
    @Column(name="request_key",nullable=false,length=128) String requestKey;
    String brand;
    @Column(columnDefinition="MEDIUMTEXT") String photo;
    long createdAt;
    long updatedAt;
}
