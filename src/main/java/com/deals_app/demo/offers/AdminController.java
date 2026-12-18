package com.deals_app.demo.offers;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.time.*;
import jakarta.persistence.*;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import tools.jackson.databind.ObjectMapper;

@RestController
@RequestMapping("/admin")
@CrossOrigin(origins="https://findmydeal-admin.web.app")
class AdminController {
    private final RegisteredMerchant verifier;
    private final EntityManager db;
    private final TransactionTemplate tx;
    private final AdminRecords records;
    private final BannerController banners;
    AdminController(ObjectMapper json,EntityManager db,TransactionTemplate tx,JdbcTemplate jdbc,BannerController banners){
        this.db=db;this.tx=tx;this.banners=banners;
        this.records=new AdminRecords(jdbc,json);
        verifier=new RegisteredMerchant(json,"findmydeal-admin","default");
    }
    @ModelAttribute
    void authorize(@RequestHeader(value="Authorization",required=false) String auth,HttpServletResponse response) throws Exception {
        response.setHeader("Cache-Control","private, no-store");
        var uid=verifier.uid(auth,false);
        var hash=MessageDigest.getInstance("SHA-256").digest(uid.getBytes(StandardCharsets.UTF_8));
        if(!HexFormat.of().formatHex(hash).equals("ef2f7cad56b374a340c79d462f247e903469c2545e609654882cf35d7b8c1655"))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }
    @GetMapping("/dashboard")
    Object dashboard(){return records.read();}

    @GetMapping("/ads")
    Object ads(){
        var slots=db.createQuery("select s.city,s.placement,s.slot,s.enabled from BannerSlot s",Object[].class)
            .getResultList().stream().map(s->Map.of("city",s[0],"placement",s[1],"slot",s[2],"enabled",s[3])).toList();
        var requests=db.createQuery("""
            select r.id,r.shop,r.shopId,r.uid,r.description,r.starts,r.ends,r.status,r.amount,r.created,
            (r.replacement is not null),s.city,s.placement,s.slot
            from BannerRequest r,BannerSlot s where r.slotId=s.id order by r.created desc
            """,Object[].class).getResultList().stream().map(row->{
                var keys="id shop shopId uid description starts ends status amount created replaced city placement slot".split(" ");
                var item=new LinkedHashMap<String,Object>();
                for(int i=0;i<keys.length;i++)item.put(keys[i],row[i]);
                return item;
            }).toList();
        return Map.of("slots",slots,"requests",requests);
    }
    record Change(String city,String placement,Integer slot,Boolean enabled,UUID id,String status,String replacement,boolean preview,String action){}
    static void check(boolean valid,String message){
        if(!valid)throw new IllegalArgumentException(message);
    }
    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    Map<String,String> conflict(IllegalArgumentException e){return Map.of("error",e.getMessage());}

    @PostMapping("/ads")
    Object change(@RequestBody Change c){
        return tx.execute(t->{
            if(c.enabled!=null){
                check(c.city!=null&&!c.city.isBlank()&&c.city.length()<=100&&("Home".equals(c.placement)||"Stores".equals(c.placement))
                    &&c.slot!=null&&c.slot>=1&&c.slot<=5,"Choose a city and slot.");
                var s=db.createQuery("from BannerSlot s where lower(s.city)=lower(:city) and s.placement=:p and s.slot=:n",BannerSlot.class)
                    .setParameter("city",c.city.strip()).setParameter("p",c.placement).setParameter("n",c.slot)
                    .setLockMode(LockModeType.PESSIMISTIC_WRITE).getResultStream().findFirst().orElse(null);
                if(s==null){
                    s=new BannerSlot();s.city=c.city.strip();s.placement=c.placement;s.slot=c.slot;db.persist(s);
                }else if(!c.enabled)check(!banners.booked(s.id,BannerController.today(),LocalDate.of(9999,12,31)),"An approved booking uses this slot.");
                s.enabled=c.enabled;
            }else{
                check(c.id!=null,"Choose an ad.");
                var id=c.id.toString();
                var slot=db.createQuery("select r.slotId from BannerRequest r where r.id=:id",Long.class)
                    .setParameter("id",id).getResultStream().findFirst().orElse(null);
                check(slot!=null,"Request missing.");
                var s=db.find(BannerSlot.class,slot,LockModeType.PESSIMISTIC_WRITE);
                var r=db.find(BannerRequest.class,id,LockModeType.PESSIMISTIC_WRITE);
                check(r!=null&&s!=null,"Refresh the dashboard.");
                if(c.preview)return Map.of("image",r.image,"replacement",Objects.toString(r.replacement,""));
                if("delete".equals(c.action))db.remove(r);
                else{
                    check("Pending".equals(r.status),"Already reviewed.");
                    if("Approved".equals(c.status)){
                        check(s.enabled&&!r.starts.isBefore(BannerController.today()),"Slot disabled or start date passed.");
                        check(!banners.booked(s.id,r.starts,r.ends),"Booking overlaps another ad.");
                        if(c.replacement!=null&&!c.replacement.isBlank())r.replacement=MerchantFeed.image(c.replacement);
                    }else check("Rejected".equals(c.status),"Invalid decision.");
                    r.status=c.status;
                }
            }
            return Map.of("ok",true);
        });
    }
}
