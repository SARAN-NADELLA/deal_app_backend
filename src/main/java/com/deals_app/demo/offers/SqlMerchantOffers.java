package com.deals_app.demo.offers;

import com.deals_app.demo.shops.shopRepository;
import jakarta.persistence.*;
import java.security.SecureRandom;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.*;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.*;
import static com.deals_app.demo.offers.OfferTerms.*;

@RestController
@ConditionalOnProperty(name="merchant.store",havingValue="sql",matchIfMissing=true)
@CrossOrigin(origins={"${merchant.origin:https://hyperlocal-deals-merchant-v2.upliftingpine17.chatgpt.site}","https://findmydeal-merchant.web.app","http://localhost:5173","http://127.0.0.1:5173"},allowPrivateNetwork="true")
class SqlMerchantOffers {
    private static final ZoneId INDIA=ZoneId.of("Asia/Kolkata");
    private final EntityManager db;
    private final TransactionTemplate tx;
    private final RegisteredMerchant session;
    private final shopRepository shops;
    private final OfferTerms terms;
    private final org.springframework.context.ApplicationEventPublisher events;
    private final ObjectMapper json;
    private final SecureRandom random=new SecureRandom();
    @Value("${merchant.public-base:http://localhost:8080}") String base;
    SqlMerchantOffers(EntityManager db,TransactionTemplate tx,RegisteredMerchant session,shopRepository shops,OfferTerms terms,ObjectMapper json,org.springframework.context.ApplicationEventPublisher events){
        this.events=events;
        this.db=db;this.tx=tx;this.session=session;this.shops=shops;this.terms=terms;this.json=json;
    }
    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<?> problem(ResponseStatusException e){return ResponseEntity.status(e.getStatusCode()).body(Map.of("detail",Objects.toString(e.getReason(),"Request denied.")));}
    int candidate(){return 1+random.nextInt(2_000_000_000);}
    static String field(JsonNode p,String k){return text(p.path(k).path("stringValue").asString(""),1000,k);}
    static double coordinate(JsonNode p,String k,double limit){
        var n=p.path(k);double value=n.has("doubleValue")?n.path("doubleValue").asDouble():n.path("integerValue").asDouble(Double.NaN);
        if(!Double.isFinite(value)||Math.abs(value)>limit)throw invalid("Check registered "+k+".");return value;
    }
    int shopId(String uid,JsonNode profile){
        var row=db.find(SqlMerchantShop.class,uid);
        if(row!=null)return row.shopId;
        int registered=profile.path("shopId").path("integerValue").asInt(0);
        int id=registered>0?registered:candidate();
        while(!db.createQuery("from SqlMerchantShop where shopId=:id",SqlMerchantShop.class).setParameter("id",id).getResultList().isEmpty() || (registered<=0&&shops.existsById(id))){
            if(registered>0)throw invalid("The registered shop ID is already assigned.");id=candidate();
        }
        row=new SqlMerchantShop();row.uid=uid;row.shopId=id;db.persist(row);return id;
    }
    @PostMapping("/merchant/shop-id")
    synchronized Map<String,Integer> register(@RequestHeader("Authorization") String header)throws Exception{
        String uid=session.uid(header,false);var profile=session.profile(uid,header);
        return Map.of("shopId",tx.execute(s->shopId(uid,profile)));
    }
    private SqlPublication publication(String uid,String key){
        return db.createQuery("from SqlPublication where uid=:uid and requestKey=:key",SqlPublication.class)
                .setParameter("uid",uid).setParameter("key",key).getResultStream().findFirst().orElse(null);
    }
    @PostMapping(value="/products",headers={"Idempotency-Key","!X-Merchant-Product"})
    @ResponseStatus(HttpStatus.CREATED)
    Offers create(@RequestHeader("Authorization")String header, @RequestHeader("Idempotency-Key")String key, @RequestBody MerchantFeed.Draft draft)throws Exception{
        return save(header,key,draft,false);
    }
    @PutMapping("/merchant/offers/{key}")
    Offers edit(@RequestHeader("Authorization")String header, @PathVariable String key, @RequestBody MerchantFeed.Draft draft)throws Exception{
        return save(header,key,draft,true);
    }
    private Offers save(String header, String key, MerchantFeed.Draft d, boolean edit)throws Exception{
        if(!key.matches("[A-Za-z0-9_-]{1,128}")||edit!=d.editing())throw invalid("Invalid offer request.");
        String uid=session.uid(header,true);var profile=session.profile(uid,header);
        String shopPhoto=session.photo(profile,uid,header);
        synchronized(this){return tx.execute(s->{
            var meta=publication(uid,key);
            if(meta!=null&&!edit){
                var saved=db.find(Offers.class,meta.id);
                if(saved==null)throw new ResponseStatusException(HttpStatus.GONE,"This offer was removed. Open Create Offer to publish a new one.");
                return saved;
            }
            if(meta==null&&edit)throw new ResponseStatusException(HttpStatus.NOT_FOUND,"This offer was not found in your local database.");
            var today=LocalDate.now(INDIA);
            if(!terms.catalog.categories().contains(d.category())||d.endDate()==null||d.endDate().isBefore(today)||
                    (d.stock()!=null&&(!(d.stock() instanceof Integer n)||n<0)))throw invalid("Check category, stock and end date.");
            var expiry=d.expiry();
            if(!expiry.isAfter(Instant.now()))throw invalid("Choose a future expiry time.");
            var prices=terms.calculate(d.type(),d.individual(),d.details());
            if(meta==null){
                meta=new SqlPublication();do{meta.id=candidate();}while(db.find(Offers.class,meta.id)!=null||db.find(SqlPublication.class,meta.id)!=null);
                meta.requestKey=key;meta.uid=uid;meta.createdAt=System.currentTimeMillis();db.persist(meta);
            }
            if(d.imageData()!=null||!edit)meta.offerPhoto=MerchantFeed.image(d.imageData());
            meta.shopPhoto=shopPhoto;
            meta.offerType=d.type();meta.individual=d.individual();meta.details=json.writeValueAsString(d.details());meta.updatedAt=System.currentTimeMillis();
            String media=base+"/merchant/media/"+meta.id+"/";
            var row=new Offers(meta.id,shopId(uid,profile),text(d.name(),120,"offer name"),text(d.description(),2000,"description"),
                    d.category(),prices.originalPrice(),prices.discountPrice(),prices.offer(),media+"offer",(Integer)d.stock(),
                    Instant.ofEpochMilli(meta.createdAt).atZone(INDIA).toLocalDate(),d.endDate(),field(profile,"name"),field(profile,"description"),
                    field(profile,"address"),field(profile,"city"),coordinate(profile,"latitude",90),coordinate(profile,"longitude",180),
                    field(profile,"category"),media+"shop",terms.catalog.rating(),terms.catalog.distance());
            row.setEndTime(d.endTime());
            db.merge(row);
            if(!edit)events.publishEvent(new NotificationService.NewOffer(row));
            notice(uid,"sql-"+UUID.randomUUID(),edit?"Offer updated":"Offer published",row.getName(),"offer",meta.updatedAt,0);
            long end=expiry.toEpochMilli();
            notice(uid,"sql-expiry-"+meta.id,"Offer ending soon",row.getName(),"expiry",Math.max(meta.updatedAt,end-86400000L),end);
            return row;
        });}
    }
    private void notice(String uid,String id,String title,String body,String kind,long date,long expiry){
        var n=new SqlOfferNotice();n.id=id;n.uid=uid;n.title=title;n.body=body;n.kind=kind;n.createdAt=date;n.expiresAt=expiry;db.merge(n);
    }
    public record CustomerNotice(int offerId,String title,String body,long createdAt) {}
    // Fetch only the item list metadata, without loading merchant images.
    void includeComboProducts(List<Object> rows) {
        Map<Integer,Offers> combos = new HashMap<>();
        for (Object row : rows) {
            if (row instanceof Offers o && o.getOffer()!=null && o.getOffer().startsWith("COMBO ")) {
                combos.put(o.getId(),o);
            }
        }
        if (combos.isEmpty()) return;
        var items = db.createQuery("select p.id,p.details from SqlPublication p where p.offerType='Combo Offer' and p.id in :ids", Object[].class)
                .setParameter("ids",combos.keySet()).getResultList();
        for (Object[] item : items) {
            if (item[1] instanceof String details && !details.isBlank()) {
                try {
                    combos.get(item[0]).includedProducts = json.readTree(details).path("included").asString("").strip();
                } catch (tools.jackson.core.JacksonException ignored) {
                    // Legacy records can still render their saved name.
                }
            }
        }
    }

    @GetMapping("/notifications/offers")
    List<CustomerNotice> recentOfferNotifications(){
        return db.createQuery("select p.id,p.shopname,p.offer,p.name,m.createdAt from SqlPublication m, Offers p where p.id=m.id and (p.startDate is null or p.startDate<=:today) and (p.endDate>:today or (p.endDate=:today and (p.endTime is null or p.endTime>:clock))) order by m.createdAt desc,p.id desc",Object[].class)
                .setParameter("today",LocalDate.now(INDIA)).setParameter("clock",LocalTime.now(INDIA))
                .setMaxResults(50).getResultList().stream().map(row -> new CustomerNotice(
                        (Integer)row[0],"New offer at "+row[1],row[2]+" on "+row[3],(Long)row[4])).toList();
    }
    @GetMapping("/merchant/workspace")
    Map<String,Object> workspace(@RequestHeader("Authorization")String header){
        String uid=session.uid(header,true);
        return tx.execute(s->{
            List<Map<String,Object>> offers=new ArrayList<>(),notifications=new ArrayList<>();
            Map<Integer,Object[]> metrics=new HashMap<>();
            for(var counts:db.createQuery("""
                    select e.offer.id, sum(case when e.viewed=true then 1 else 0 end),
                           sum(case when e.liked=true then 1 else 0 end)
                    from OfferEngagement e where e.offer.id in
                       (select p.id from SqlPublication p where p.uid=:uid)
                    group by e.offer.id
                    """,Object[].class).setParameter("uid",uid).getResultList())
                metrics.put((Integer)counts[0],counts);
            for(var m:db.createQuery("from SqlPublication where uid=:uid",SqlPublication.class).setParameter("uid",uid).getResultList()){
                var p=db.find(Offers.class,m.id);
                if(p==null) {
                    // Legacy cleanup removed the customer row but left the owner and reminder.
                    var n=db.find(SqlOfferNotice.class,"sql-expiry-"+m.id);
                    if(n==null || !uid.equals(n.uid) || n.expiresAt<=0 || n.expiresAt>System.currentTimeMillis())continue;
                    var old=new HashMap<String,Object>();
                    old.put("id",m.requestKey); old.put("publishedId",m.id); old.put("partialArchive",true);
                    old.put("title",n.body); old.put("productId",""); old.put("description","");
                    old.put("category",""); old.put("type",m.offerType); old.put("individual",m.individual);
                    old.put("details",json.readTree(m.details)); old.put("discount",m.offerType);
                    try {
                        var fields=new HashMap<String,String>();
                        json.readTree(m.details).properties().forEach(e->fields.put(e.getKey(),e.getValue().asString("")));
                        old.put("discount",terms.calculate(m.offerType,m.individual,fields).offer());
                    } catch(IllegalArgumentException | ResponseStatusException ignored) { /* legacy terms */ }
                    old.put("imageUrl",base+"/merchant/media/"+m.id+"/offer");
                    old.put("createdAt",m.createdAt); old.put("updatedAt",m.updatedAt);
                    old.put("startsAt",m.createdAt); old.put("endsAt",n.expiresAt);
                    offers.add(old);
                    continue;
                }
                var item=new HashMap<String,Object>();item.put("id",m.requestKey);item.put("publishedId",m.id);
                var counts=metrics.get(m.id);
                item.put("views",counts==null?0L:counts[1]);
                item.put("likes",counts==null?0L:counts[2]);
                item.put("title",p.getName());item.put("discount",p.getOffer());item.put("description",p.getDescription());item.put("productId","");
                item.put("category",p.getCategory());item.put("type",m.offerType);item.put("individual",m.individual);item.put("stock",p.getStock());
                item.put("details",json.readTree(m.details));item.put("createdAt",m.createdAt);item.put("updatedAt",m.updatedAt);item.put("startsAt",m.createdAt);
                var end=p.getEndTime()==null?p.getEndDate().plusDays(1).atStartOfDay(INDIA):p.getEndDate().atTime(p.getEndTime()).atZone(INDIA);
                item.put("endTime",p.getEndTime()==null?null:p.getEndTime().toString());item.put("endsAt",end.toInstant().toEpochMilli());item.put("imageUrl",p.getImageUrl());offers.add(item);
            }
            for(var n:db.createQuery("from SqlOfferNotice where uid=:uid",SqlOfferNotice.class).setParameter("uid",uid).getResultList())
                notifications.add(Map.of("id",n.id,"title",n.title,"body",n.body,"type",n.kind,"read",n.seen,"createdAt",n.createdAt,"expiresAt",n.expiresAt,"imageUrl",""));
            var shop=db.find(SqlMerchantShop.class,uid);
            Map<String,Object> data=new HashMap<>();data.put("offers",offers);data.put("notifications",notifications);
            if (shop != null) {
                data.put("shopId", shop.shopId);
                var totals=db.createQuery("""
                    select coalesce(sum(case when e.viewed=true then 1 else 0 end),0),
                           coalesce(sum(case when e.liked=true then 1 else 0 end),0)
                    from StoreEngagement e where e.shop.id=:id
                    """,Object[].class).setParameter("id",shop.shopId).getSingleResult();
                data.put("storeViews",totals[0]);
                data.put("storeLikes",totals[1]);
                var profile = shops.findById(shop.shopId);
                profile.map(com.deals_app.demo.shops.shops::getPublicShopNumber).ifPresent(phone -> data.put("phone", phone));
            }
            return data;
        });
    }
    @PostMapping("/merchant/notifications/read")
    void read(@RequestHeader("Authorization")String header,@RequestBody List<String> ids){
        String uid=session.uid(header,true);
        if(!ids.isEmpty())tx.executeWithoutResult(s->db.createQuery("update SqlOfferNotice set seen=true where uid=:uid and id in :ids")
                .setParameter("uid",uid).setParameter("ids",ids).executeUpdate());
    }
    @DeleteMapping("/merchant/offers/{key}")
    synchronized void delete(@RequestHeader("Authorization")String header,@PathVariable String key){
        String uid=session.uid(header,true);tx.executeWithoutResult(s->{var m=publication(uid,key);if(m==null)return;
            var product=db.find(Offers.class,m.id);if(product!=null)db.remove(product);
            db.remove(m);var reminder=db.find(SqlOfferNotice.class,"sql-expiry-"+m.id);if(reminder!=null)db.remove(reminder);});
    }
    @GetMapping("/merchant/media/{id}/{kind:offer|shop}")
    ResponseEntity<byte[]> media(@PathVariable int id,@PathVariable String kind){
        var m=db.find(SqlPublication.class,id);if(m==null)return ResponseEntity.notFound().build();
        String photo=kind.equals("shop")?m.shopPhoto:m.offerPhoto;
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(photo.substring(5,photo.indexOf(';')))).body(Base64.getDecoder().decode(photo.substring(photo.indexOf(',')+1)));
    }
}
