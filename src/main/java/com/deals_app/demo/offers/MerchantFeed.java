package com.deals_app.demo.offers;

import com.google.cloud.Timestamp;
import com.google.cloud.firestore.*;
import com.google.firebase.*;
import com.google.firebase.auth.*;
import com.google.firebase.cloud.FirestoreClient;
import com.google.auth.oauth2.GoogleCredentials;
import com.deals_app.demo.shops.shopRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import java.security.SecureRandom;
import java.time.*;
import java.util.*;
import java.util.concurrent.ExecutionException;
import static com.deals_app.demo.offers.OfferTerms.*;

@RestController
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name="merchant.store",havingValue="firestore")
@CrossOrigin(origins = {"${merchant.origin:https://hyperlocal-deals-merchant-v2.upliftingpine17.chatgpt.site}", "https://findmydeal-merchant.web.app","http://localhost:5173", "http://127.0.0.1:5173", "http://127.0.0.1:4173"})
public class MerchantFeed {
    private final OfferTerms terms;
    private final OfferRepository legacy;
    private final shopRepository shops;
    private final SecureRandom ids=new SecureRandom();
    private static final ZoneId INDIA=ZoneId.of("Asia/Kolkata");
    @Value("${merchant.enabled:${RENDER:false}}") boolean enabled;
    @Value("${merchant.public-base:${RENDER_EXTERNAL_URL:http://localhost:8080}}") String base;
    @Value("${merchant.project:hyperlocal-deals-app}") String project;
    @Value("${merchant.database:default}") String database;
    @Value("${merchant.bucket:hyperlocal-deals-app.firebasestorage.app}") String bucket;
    private FirebaseApp app;
    MerchantFeed(OfferTerms terms, OfferRepository legacy, shopRepository shops){this.terms=terms;this.legacy=legacy;this.shops=shops;}
    synchronized FirebaseApp app() throws Exception{
        if(!enabled)throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Merchant publishing is not configured.");
        if(app==null)app=FirebaseApp.initializeApp(FirebaseOptions.builder().setProjectId(project).setCredentials(credentials()).build(),"merchant-offers");
        return app;
    }
    GoogleCredentials credentials() throws Exception {
        if(project.startsWith("demo-") && "127.0.0.1:8085".equals(System.getenv("FIRESTORE_EMULATOR_HOST")) && "127.0.0.1:9099".equals(System.getenv("FIREBASE_AUTH_EMULATOR_HOST")))
            return GoogleCredentials.create(new com.google.auth.oauth2.AccessToken("owner",null));
        return GoogleCredentials.getApplicationDefault();
    }
    Firestore db() throws Exception{return FirestoreClient.getFirestore(app(),database);}
    String owner(String header,boolean verified)throws Exception{
        if(header==null||!header.startsWith("Bearer "))throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        try{var token=FirebaseAuth.getInstance(app()).verifyIdToken(header.substring(7));if(verified&&!token.isEmailVerified())throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Verify your email.");return token.getUid();}
        catch(FirebaseAuthException e){throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Please sign in again.");}
    }
    int candidate(){return 1+ids.nextInt(2_000_000_000);}
    static <T>T await(com.google.api.core.ApiFuture<T> future)throws Exception{
        try{return future.get();}catch(ExecutionException e){if(e.getCause() instanceof Exception cause)throw cause;throw e;}
    }
    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<Map<String,String>> problem(ResponseStatusException e){return ResponseEntity.status(e.getStatusCode()).body(Map.of("detail",Objects.toString(e.getReason(),"Request denied.")));}
    @PostMapping("/merchant/shop-id")
    public Map<String,Object> register(@RequestHeader("Authorization") String header)throws Exception{
        return Map.of("shopId",shopId(owner(header,false)));
    }
    long shopId(String uid)throws Exception{
        var db=db();var shop=db.document("merchantAccounts/"+uid);
        return await(db.runTransaction(tx->{
            var data=tx.get(shop).get();if(!data.exists())throw invalid("Complete your shop profile.");
            Long existing=data.getLong("shopId");boolean reuse=existing!=null&&existing>0;
            long id=reuse?existing:candidate();
            while(true){
                var slot=db.document("merchantShopIds/"+id);var seen=tx.get(slot).get();
                if(seen.exists()&&uid.equals(seen.getString("uid")))return id;
                if(!seen.exists()&&(reuse||!shops.existsById((int)id))){tx.create(slot,Map.of("uid",uid));tx.update(shop,"shopId",id);return id;}
                if(reuse)throw invalid("This registered shop ID needs an ownership review.");
                id=candidate();
            }
        }));
    }
    public record Draft(String name,String description,String category,String type,boolean individual,Map<String,String> details,Object stock,LocalDate endDate,LocalTime endTime,String imageData,boolean editing){
        Instant expiry() {
            if(endTime!=null && (endTime.getSecond()!=0 || endTime.getNano()!=0))throw invalid("Choose an end time with hours and minutes.");
            return endTime==null ? endDate.plusDays(1).atStartOfDay(INDIA).toInstant() : endDate.atTime(endTime).atZone(INDIA).toInstant();
        }
    }
    static String image(Object value){if(!(value instanceof String s)||!s.startsWith("data:image/webp;base64,")||s.length()>360000)throw invalid("Choose a valid WebP photo.");
        byte[] bytes;try{bytes=Base64.getDecoder().decode(s.substring(23));}catch(IllegalArgumentException e){throw invalid("Invalid image.");}
        if(bytes.length<12||bytes[0]!=82||bytes[1]!=73||bytes[2]!=70||bytes[3]!=70||bytes[8]!=87||bytes[9]!=69||bytes[10]!=66||bytes[11]!=80)throw invalid("Invalid WebP image.");return s;}
    static String field(DocumentSnapshot d,String key){return text(d.getString(key),1000,"shop "+key);}
    static Timestamp stamp(Instant i){return Timestamp.ofTimeSecondsAndNanos(i.getEpochSecond(),i.getNano());}
    @PostMapping(value="/products", headers={"Idempotency-Key","!X-Merchant-Product"})
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String,Object> publish(@RequestHeader("Authorization") String header, @RequestHeader("Idempotency-Key") String key,@RequestBody Draft draft)throws Exception{
        if(!key.matches("[a-zA-Z0-9_-]{1,128}") || draft.editing())throw invalid("Invalid publication request.");
        return save(header,key,draft);
    }
    @PutMapping("/merchant/offers/{key:[a-zA-Z0-9_-]{1,128}}")
    public Map<String,Object> save(@RequestHeader("Authorization")String header,@PathVariable String key,@RequestBody Draft d)throws Exception{
        String uid=owner(header,true),name=text(d.name,120,"name"),description=text(d.description,2000,"description");
        if(!terms.catalog.categories().contains(d.category)||d.stock!=null&&(!(d.stock instanceof Integer n)||n<0)||d.endDate==null)throw invalid("Check category, stock, and end date.");
        var calculated=terms.calculate(d.type,d.individual,d.details);long sid=shopId(uid);
        var db=db();var shop=db.document("merchantAccounts/"+uid);var row=shop.collection("offers").document(key);
        return await(db.runTransaction(tx->{
            var profile=tx.get(shop).get();var old=tx.get(row).get();
            if(d.editing&&!old.exists())throw invalid("This offer was removed.");
            Long saved=old.exists()?old.getLong("publishedId"):null;
            if(old.exists()&&!d.editing&&saved==null)throw invalid("This offer already exists.");
            long id=saved==null?candidate():saved;
            var published=db.document("merchantPublishedOffers/"+id);
            while(saved==null&&(tx.get(published).get().exists()||legacy.existsById((int)id))){id=candidate();published=db.document("merchantPublishedOffers/"+id);}
            var previous=saved==null?null:tx.get(published).get();
            if(previous!=null&&(!previous.exists()||!uid.equals(previous.getString("owner"))))throw invalid("Offer association is invalid.");
            if(!d.editing&&previous!=null)return (Map<String,Object>)previous.get("payload");
            var now=Instant.now();var today=now.atZone(INDIA).toLocalDate();
            var first=old.getTimestamp("startsAt");var start=first==null?today:first.toDate().toInstant().atZone(INDIA).toLocalDate();
            if(d.endDate.isBefore(start)||d.endDate.isBefore(today))throw invalid("The offer end date has passed.");
            String photo=image(d.imageData==null?old.get("imageData"):d.imageData);
            String shopPhoto=profile.getString("imageData");
            if(shopPhoto==null||shopPhoto.isEmpty()){
                String path=profile.getString("imagePath");
                if(path==null||!path.startsWith("merchants/"+uid+"/shop/"))throw invalid("Complete your shop photo.");
                shopPhoto="";
            }else shopPhoto=image(shopPhoto);
            Map<String,Object> p=new LinkedHashMap<>();p.put("id",id);p.put("shopId",sid);p.put("name",name);p.put("description",description);p.put("category",d.category);
            p.put("originalPrice",calculated.originalPrice());p.put("discountPrice",calculated.discountPrice());p.put("offer",calculated.offer());
            if ("Combo Offer".equals(d.type)) p.put("includedProducts",d.details.get("included"));
            p.put("imageUrl",base+"/merchant/media/"+id+"/offer");p.put("stock",d.stock);p.put("startDate",start.toString());p.put("endDate",d.endDate.toString());
            p.put("shopname",field(profile,"name"));p.put("shopdescription",field(profile,"description"));p.put("city",field(profile,"city"));p.put("address",field(profile,"address"));
            for(String k:List.of("latitude","longitude")){Object v=profile.get(k);if(!(v instanceof Number n)||!Double.isFinite(n.doubleValue())||Math.abs(n.doubleValue())>(k.equals("latitude")?90:180))throw invalid("Complete your registered coordinates.");p.put(k,v);}
            p.put("shopcategory",field(profile,"category"));p.put("shopimageUrl",base+"/merchant/media/"+id+"/shop");p.put("rating",terms.catalog.rating());p.put("distance",terms.catalog.distance());
            var expiry=d.expiry();if(!expiry.isAfter(now))throw invalid("Choose a future expiry time.");
            p.put("endTime",d.endTime==null?null:d.endTime.toString());var end=stamp(expiry);var fields=new HashMap<String,Object>();
            fields.put("publishedId",id);fields.put("title",name);fields.put("description",description);fields.put("discount",calculated.offer());fields.put("productId",Objects.toString(old.get("productId"),""));
            fields.put("startsAt",first==null?stamp(now):first);fields.put("endsAt",end);fields.put("endTime",p.get("endTime"));fields.put("createdAt",old.exists()?old.get("createdAt"):stamp(now));fields.put("updatedAt",stamp(now));
            fields.put("imagePath","");fields.put("imageData",photo);fields.put("type",d.type);fields.put("category",d.category);fields.put("details",d.details);fields.put("stock",d.stock);fields.put("individual",d.individual);
            tx.set(row,fields);tx.set(published,Map.of("owner",uid,"payload",p,"offerPhoto",photo,"shopPhoto",shopPhoto));
            var notices=shop.collection("notifications");tx.set(notices.document(),Map.of("title",d.editing?"Offer updated":"Offer published","body",name,"read",false,"type","offer","createdAt",stamp(now),"imagePath",""));
            var due=end.toDate().toInstant().minusSeconds(86400);tx.set(notices.document("expiry-"+key),Map.of("title","Offer ending soon","body",name,"type","expiry","read",false,"createdAt",stamp(due.isBefore(now)?now:due),"expiresAt",end,"imagePath",""));return p;
        }));
    }
    @DeleteMapping("/merchant/offers/{key:[a-zA-Z0-9_-]{1,128}}")
    public void delete(@RequestHeader("Authorization")String header,@PathVariable String key)throws Exception{
        String uid=owner(header,true);var db=db();var row=db.document("merchantAccounts/"+uid+"/offers/"+key);
        await(db.runTransaction(tx->{var snap=tx.get(row).get();if(!snap.exists())return null;Long id=snap.getLong("publishedId");
            if(id!=null){var pub=db.document("merchantPublishedOffers/"+id);if(!uid.equals(tx.get(pub).get().getString("owner")))throw invalid("Invalid shop association.");tx.delete(pub);}
            tx.delete(row);tx.delete(db.document("merchantAccounts/"+uid+"/notifications/expiry-"+key));return null;}));
    }
    List<Object> feed(List<Offers> existing)throws Exception{List<Object> all=new ArrayList<>(existing);if(enabled)for(var doc:db().collection("merchantPublishedOffers").select("payload").get().get().getDocuments())all.add(doc.get("payload"));return all;}
    @GetMapping("/merchant/media/{id}/{kind:offer|shop}")
    public ResponseEntity<byte[]> media(@PathVariable long id,@PathVariable String kind)throws Exception{
        var doc=db().document("merchantPublishedOffers/"+id).get().get();if(!doc.exists())return ResponseEntity.notFound().build();
        if(kind.equals("shop")&&Objects.toString(doc.get("shopPhoto"),"").isEmpty()){
            String uid=doc.getString("owner");var profile=db().document("merchantAccounts/"+uid).get().get();String current=profile.getString("imageData");
            if(current!=null&&!current.isEmpty())return ResponseEntity.ok().contentType(MediaType.parseMediaType("image/webp")).body(Base64.getDecoder().decode(image(current).substring(23)));
            String path=profile.getString("imagePath");if(path==null||!path.startsWith("merchants/"+uid+"/shop/"))return ResponseEntity.notFound().build();
            var blob=com.google.firebase.cloud.StorageClient.getInstance(app()).bucket(bucket).get(path);
            if(blob==null||blob.getSize()>5242880||!Set.of("image/webp","image/jpeg","image/png").contains(blob.getContentType()))return ResponseEntity.notFound().build();
            return ResponseEntity.ok().contentType(MediaType.parseMediaType(blob.getContentType())).body(blob.getContent());
        }
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("image/webp")).body(Base64.getDecoder().decode(doc.getString(kind+"Photo").substring(23)));
    }
}
