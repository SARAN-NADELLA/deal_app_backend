package com.deals_app.demo.offers;

import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.*;
import static com.deals_app.demo.offers.OfferTerms.*;
import static com.deals_app.demo.offers.SqlMerchantOffers.field;

@Entity
@Table(name="banner_slot",uniqueConstraints=@UniqueConstraint(columnNames={"city","placement","position_no"}))
class BannerSlot {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) Long id;
    @Column(nullable=false,length=100) String city;
    @Column(nullable=false,length=10) String placement;
    @Column(name="position_no",nullable=false) int slot;
    boolean enabled;
}

@Entity
@Table(name="banner_request",indexes=@Index(columnList="slot_id,status,starts,ends"))
class BannerRequest {
    @Id @Column(length=36) String id;
    @Column(name="slot_id",nullable=false) long slotId;
    @Column(length=128,nullable=false) String uid;
    @Column(name="shop_id") int shopId;
    String shop;
    @Column(length=500) String description;
    @Column(columnDefinition="MEDIUMTEXT") String image;
    @Column(columnDefinition="MEDIUMTEXT") String replacement;
    LocalDate starts,ends;
    int amount;
    @Column(length=16) String status;
    long created;
}

@RestController
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(name="merchant.store",havingValue="sql",matchIfMissing=true)
@CrossOrigin(origins={"${merchant.origin:https://hyperlocal-deals-merchant-v2.upliftingpine17.chatgpt.site}","https://findmydeal-merchant.web.app","http://localhost:5173","http://127.0.0.1:5173"},allowPrivateNetwork="true")
class BannerController {
    private final EntityManager db;
    private final TransactionTemplate tx;
    private final RegisteredMerchant session;
    private final SqlMerchantOffers merchant;
    BannerController(EntityManager db,TransactionTemplate tx,RegisteredMerchant session,SqlMerchantOffers merchant){
        this.db=db;this.tx=tx;this.session=session;this.merchant=merchant;
    }
    record Draft(UUID id,String placement,int slot,LocalDate starts,LocalDate ends,String image,String description){}
    record Entry(String id,String placement,int slot,String city,LocalDate starts,LocalDate ends,int amount,String status,String description){}
    record Slide(int slot,String image,String description,int shopId,String shop,LocalDate ends){}
    static LocalDate today(){return LocalDate.now(OfferScheduler.INDIA);}
    static int price(String placement,LocalDate starts,LocalDate ends){
        if(!List.of("Home","Stores").contains(Objects.toString(placement,""))||starts==null||ends==null||starts.isBefore(today())||ends.isBefore(starts)||ends.isAfter(LocalDate.of(9999,12,31)))throw invalid("Select a page and valid dates.");
        return Math.toIntExact((starts.until(ends,java.time.temporal.ChronoUnit.DAYS)+1)*("Home".equals(placement)?99:59));
    }
    List<BannerSlot> slots(String city,String page){
        return db.createQuery("from BannerSlot s where lower(s.city)=lower(:city) and s.placement=:page and s.enabled=true order by s.slot",BannerSlot.class)
            .setParameter("city",city.strip()).setParameter("page",page).getResultList();
    }
    boolean booked(long id, LocalDate start, LocalDate end){
        return db.createQuery("select count(r) from BannerRequest r where r.slotId=:slot and r.status='Approved' and r.starts<=:end and r.ends>=:start",Long.class)
            .setParameter("slot",id).setParameter("start",start).setParameter("end",end).getSingleResult()>0;
    }
    @GetMapping("/merchant/banners")
    Map<String,Object> availability(@RequestHeader("Authorization") String header,@RequestParam String placement,@RequestParam LocalDate starts,@RequestParam LocalDate ends)throws Exception{
        String uid=session.uid(header,true),city=field(session.profile(uid,header),"city");
        int total=price(placement,starts,ends);
        var available=slots(city,placement).stream().filter(s->!booked(s.id,starts,ends)).map(s->s.slot).toList();
        var history=db.createQuery("select r,s from BannerRequest r, BannerSlot s where r.slotId=s.id and r.uid=:uid order by r.created desc",Object[].class).setParameter("uid",uid).getResultList().stream().map(pair->{
            var r=(BannerRequest)pair[0];var s=(BannerSlot)pair[1];
            return new Entry(r.id,s.placement,s.slot,s.city,r.starts,r.ends,r.amount,r.status,r.description);
        }).toList();
        return Map.of("city",city,"slots",available,"amount",total,"requests",history);
    }
    @PostMapping("/merchant/banners")
    Map<String,String> request(@RequestHeader("Authorization") String header,@RequestBody Draft d)throws Exception{
        String uid=session.uid(header,true);var profile=session.profile(uid,header);
        String city=field(profile,"city");
        int amount=price(d.placement,d.starts,d.ends);
        if(d.id==null||d.slot<1||d.slot>5)throw invalid("Choose an available slot.");
        return tx.execute(t->{
            var s=slots(city,d.placement).stream().filter(x->x.slot==d.slot).findFirst().orElseThrow(()->invalid("This slot is unavailable."));
            db.refresh(s,LockModeType.PESSIMISTIC_WRITE);
            String id=d.id.toString();
            var old=db.find(BannerRequest.class,id);
            if(old!=null&&uid.equals(old.uid))return Map.of("id",id);
            if(old!=null||!s.enabled||booked(s.id,d.starts,d.ends))throw invalid("Please refresh and choose an available slot.");
            var r=new BannerRequest();r.id=id;r.slotId=s.id;r.uid=uid;r.shopId=merchant.shopId(uid,profile);
            r.shop=field(profile,"name");r.amount=amount;r.starts=d.starts;r.ends=d.ends;
            r.description=text(d.description,500,"description");r.image=MerchantFeed.image(d.image);
            r.status="Pending";r.created=System.currentTimeMillis();db.persist(r);
            return Map.of("id",id);
        });
    }
    @DeleteMapping("/merchant/banners/{id}")
    @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
    void deleteBanner(@RequestHeader("Authorization") String header,@PathVariable UUID id) throws Exception {
        String uid=session.uid(header,true);
        tx.executeWithoutResult(t->{
            int affected=db.createQuery("delete from BannerRequest r where r.id=:id and r.uid=:uid")
                .setParameter("id",id.toString()).setParameter("uid",uid).executeUpdate();
            if(affected!=1) throw new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.NOT_FOUND,"Ad not found.");
        });
    }

    @GetMapping("/banners")
    List<Slide> feed(@RequestParam String city,@RequestParam String placement){
        if(city.isBlank())return List.of();
        return db.createQuery("select s.slot,coalesce(r.replacement,r.image),r.description,r.shopId,r.shop,r.ends from BannerRequest r,BannerSlot s where s.id=r.slotId and s.enabled=true and s.placement=:page and lower(s.city)=lower(:city) and r.status='Approved' and r.starts<=:day and r.ends>=:day order by s.slot", Object[].class)
            .setParameter("city",city.strip()).setParameter("page",placement).setParameter("day",today()).getResultList().stream()
            .map(a->new Slide((int)a[0],(String)a[1],(String)a[2],(int)a[3],(String)a[4],(LocalDate)a[5])).toList();
    }
}