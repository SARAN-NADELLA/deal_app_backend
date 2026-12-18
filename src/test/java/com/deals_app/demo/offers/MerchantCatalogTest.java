package com.deals_app.demo.offers;

import java.net.URI;
import java.net.http.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import tools.jackson.databind.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
        "spring.datasource.url=jdbc:h2:mem:merchant_catalog;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa", "spring.datasource.password=",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "merchant.store=sql"
})
class MerchantCatalogTest {
    @LocalServerPort int port;
    @Autowired ObjectMapper json;
    @Autowired OfferRepository offers;

    @Test
    void comboItemsAppearInCityFeed() throws Exception {
        var today=java.time.LocalDate.now(OfferScheduler.INDIA);
        var o=new Offers(); o.setId(984); o.setName("Lunch"); o.setCity("TestCity");
        o.setOffer("COMBO ₹499"); o.setStartDate(today); o.setEndDate(today.plusDays(1)); offers.save(o);
        try {
            var p=new SqlPublication(); p.id=984; p.uid="combo-owner"; p.requestKey="lunch";
            p.offerType="Combo Offer"; p.details=json.writeValueAsString(Map.of("included","Pizza, Fries, Cola","price","499"));
            tx.executeWithoutResult(t->db.persist(p));
            var item=call("GET","/offers?city=TestCity",null,200,false).get(0);
            assertEquals("Pizza, Fries, Cola",item.path("includedProducts").asString());
            assertEquals("Lunch",item.path("name").asString());
            assertFalse(item.has("details"));
        } finally {
            tx.executeWithoutResult(t->db.createQuery("delete from SqlPublication p where p.id=984").executeUpdate());
            offers.deleteById(984);
        }
    }

    @Test
    void archiveIsMerchantOnlyAndSurvivesExpiry() throws Exception {
        when(merchant.uid(eq("Bearer merchant"),anyBoolean())).thenReturn("archive-owner");
        var today=java.time.LocalDate.now(OfferScheduler.INDIA);
        var o=new Offers(); o.setId(951); o.setName("Past sale"); o.setCity("Eluru");
        o.setStartDate(today.minusDays(3));o.setEndDate(today.minusDays(1));offers.save(o);
        tx.executeWithoutResult(t->{
            for(int id:List.of(951,952)){
                var m=new SqlPublication(); m.id=id;m.uid="archive-owner";m.requestKey="past"+id;
                m.details="{}";m.offerType="Free Service";db.persist(m);
            }
            var n=new SqlOfferNotice(); n.id="sql-expiry-952";n.uid="archive-owner";
            n.expiresAt=System.currentTimeMillis()-10000;n.body="Old sale";n.kind="expiry";n.title="Offer ending soon";db.persist(n);
        });
        try {
            assertEquals(0,call("GET","/offers?city=Eluru",null,200,false).size());
            assertEquals(0,call("GET","/notifications/offers",null,200,false).size());
            var rows=call("GET","/merchant/workspace",null,200,false).path("offers");
            assertEquals(2,rows.size());
            assertTrue(rows.toString().contains("Old sale"));
            assertTrue(offers.existsById(951));
            var noon=today.atTime(12,0).atZone(OfferScheduler.INDIA);
            o.setEndDate(today);o.setEndTime(java.time.LocalTime.NOON);
            assertTrue(OfferScheduler.active(o,noon.minusSeconds(1)));
            assertFalse(OfferScheduler.active(o,noon));
            o.setEndTime(null);assertTrue(OfferScheduler.active(o,noon));
        }finally{
            call("DELETE","/merchant/offers/past951",null,200,false);
            call("DELETE","/merchant/offers/past952",null,200,false);
        }
    }

    @Test
    void localTrendScoresUseOnlyAvailableOffers() throws Exception {
        var today=java.time.LocalDate.now(java.time.ZoneId.of("Asia/Kolkata"));
        try {
            for(int i=1;i<=6;i++){
                var o=new Offers();
                o.setId(960+i);
                o.setCity(i==3?"Other":" Eluru ");
                o.setStartDate(i==4?today.plusDays(1):today.minusDays(i==1?7:0));
                o.setEndDate(i==5?today.minusDays(1):today.plusDays(2));
                if(i==6)o.setStock(0);
                offers.save(o);
            }
            String endpoint="/offers/trending?city=elURU";
            var initial=call("GET",endpoint,null,200,false);
            assertEquals(2,initial.size());
            assertEquals(962,initial.get(0).path("id").asInt());
            assertEquals(0.5,initial.get(1).path("freshness").asDouble(),0.001);
            var body=json.writeValueAsString(Map.of("visitor","a".repeat(32),"viewed",true,"liked",true,"revision",1));
            call("PUT","/offers/961/engagement",body,204,false);
            var ranked=call("GET",endpoint,null,200,false);
            assertEquals(961,ranked.get(0).path("id").asInt());
            assertTrue(ranked.get(0).path("popularity").asDouble()>0);
            assertEquals(0,call("GET","/offers/trending?city=",null,200,false).size());
        } finally {
            offers.deleteAllById(List.of(961,962,963,964,965,966));
        }
    }

    @Test
    void cityFilter() throws Exception {
        int id = 700;
        for (String city : new String[]{" Eluru ", "ELURU", "Eluru Rural", "New Delhi", null}) {
            Offers offer = new Offers();
            offer.setId(id++);
            offer.setCity(city);
            offers.save(offer);
        }
        try {
            assertEquals(5,call("GET","/offers",null,200,false).size());
            assertEquals(2,call("GET","/offers?city=%20elUru%20",null,200,false).size());
            assertEquals(1,call("GET","/offers?city=New%20Delhi",null,200,false).size());
            assertEquals(0,call("GET","/offers?city=",null,200,false).size());
            assertEquals(0,call("GET","/offers?city=Delhi",null,200,false).size());
            assertEquals(3,call("GET","/offers/cities",null,200,false).size());
        } finally {
            offers.deleteAllById(List.of(700,701,702,703,704));
        }
    }
    @MockitoBean RegisteredMerchant merchant;
    private final HttpClient http=HttpClient.newHttpClient();
    private final String photo="data:image/webp;base64,UklGRiIAAABXRUJQVlA4IBYAAAAwAQCdASoBAAEALmk0mk0iIiIiIgBoSygABc6zbAAA";

    @Test
    void publishesProductAndRefreshesCustomerShopData() throws Exception {
        when(merchant.uid(eq("Bearer merchant"),anyBoolean())).thenReturn("merchant");
        when(merchant.photo(any(),eq("merchant"),eq("Bearer merchant"))).thenReturn(photo);
        when(merchant.profile("merchant","Bearer merchant")).thenReturn(profile("Original Shop"),profile("Updated Shop"));

        String product=json.writeValueAsString(Map.of("name","Test product","brand","Test brand","category","Electronics",
                "description","Test description","imageUrl",photo,"stock",10,"shopname","Untrusted name","originalPrice",100,"discountPrice",80));
        JsonNode created=call("POST","/products",product,201,true);
        assertEquals(18,created.size());
        var path="/products/"+created.path("id").asInt()+"/engagement";
        var like=json.writeValueAsString(Map.of("visitor","c".repeat(32),"viewed",true,"liked",true,"revision",1));
        assertEquals(0,call("GET","/merchant/products",null,200,false).get(0).path("likes").asInt(-1));
        call("PUT",path,like,204,false);
        call("PUT",path,like,204,false);
        var stats=call("GET","/merchant/products",null,200,false).get(0);
        assertEquals(1,stats.path("views").asInt());
        assertEquals(1,stats.path("likes").asInt());
        call("PUT",path,json.writeValueAsString(Map.of("visitor","c".repeat(32),"viewed",true,"liked",false,"revision",2)),204,false);
        call("PUT",path,like,204,false);
        assertEquals(0,call("GET","/merchant/products",null,200,false).get(0).path("likes").asInt(-1));
        when(merchant.uid(eq("Bearer merchant"),anyBoolean())).thenReturn("someone-else");
        assertEquals(0,call("GET","/merchant/products",null,200,false).size());
        when(merchant.uid(eq("Bearer merchant"),anyBoolean())).thenReturn("merchant");
        assertEquals(10,created.path("stock").asInt());
        assertEquals(80,created.path("discountPrice").asInt());
        assertEquals("Original Shop",created.path("shopname").asString());
        assertEquals(created.path("id"),call("POST","/products",product,201,true).path("id"));
        assertEquals(1,call("GET","/products",null,200,false).size());
        assertEquals(1,call("GET","/merchant/products",null,200,false).size());
        assertEquals(200,send("GET",URI.create(created.path("imageUrl").asString()).getPath(),null,false).statusCode());
        call("POST","/merchant/shop-profile","{\"phone\":\"\"}",400,false);
        var shopId=call("POST","/merchant/shop-profile","{\"phone\":\"+919876543210\"}",200,false).path("shopId");
        var shop=call("GET","/shops",null,200,false).get(0);
        assertEquals(shopId,shop.path("id"));
        var shopRoute="/shops/"+shopId.asInt()+"/engagement";
        assertEquals(0,call("GET","/merchant/workspace",null,200,false).path("storeViews").asInt(-1));
        call("PUT",shopRoute,like,204,false);
        call("PUT",shopRoute,like,204,false);
        var workspace=call("GET","/merchant/workspace",null,200,false);
        assertEquals(1,workspace.path("storeViews").asInt());
        assertEquals(1,workspace.path("storeLikes").asInt());
        call("PUT",shopRoute,json.writeValueAsString(Map.of("visitor","c".repeat(32),"viewed",true,"liked",false,"revision",2)),204,false);
        assertEquals(0,call("GET","/merchant/workspace",null,200,false).path("storeLikes").asInt(-1));
        var cities=call("GET","/shops/cities",null,200,false);
        assertEquals(1,cities.size());
        assertEquals("eluru",cities.get(0).asString());
        assertEquals("+919876543210",shop.path("shop_number").asString());
        assertEquals("+919876543210",call("GET","/merchant/workspace",null,200,false).path("phone").asString());
        assertEquals("Updated Shop",shop.path("name").asString());
        assertEquals("09:00",shop.path("opening_time").asString());
        assertEquals("Updated Shop",call("GET","/products",null,200,false).get(0).path("shopname").asString());
        call("PATCH","/merchant/products/test-key","{\"stock\":0}",200,false);
        assertEquals(0,call("GET","/products",null,200,false).get(0).path("stock").asInt());
        call("DELETE","/merchant/products/test-key",null,200,false);
        assertEquals(0,call("GET","/products",null,200,false).size());
    }

    @Autowired jakarta.persistence.EntityManager db;
    @Autowired org.springframework.transaction.support.TransactionTemplate tx;

    @Test
    void engagementCountsAreScopedAndIdempotent() throws Exception {
        when(merchant.uid(eq("Bearer merchant"),anyBoolean())).thenReturn("owner");
        Offers offer=new Offers();
        offer.setId(910);
        offer.setName("Shoes");
        offer.setEndDate(java.time.LocalDate.now().plusDays(7));
        offers.save(offer);
        tx.executeWithoutResult(t->{
            var pub=new SqlPublication();
            pub.id=910; pub.uid="owner"; pub.requestKey="engagement-test"; pub.details="{}";
            db.persist(pub);
        });
        try {
            String path="/offers/910/engagement";
            String body=json.writeValueAsString(Map.of("visitor","a".repeat(32),"viewed",true,"liked",true,"revision",1));
            assertEquals(0,metrics().path("views").asInt(-1));
            call("PUT",path,"{}",400,false);
            call("PUT","/offers/911/engagement",body,404,false);
            call("PUT",path,body,204,false);
            call("PUT",path,body,204,false);
            assertEquals(1,metrics().path("likes").asInt());
            assertEquals(1,metrics().path("views").asInt());
            call("PUT",path,json.writeValueAsString(Map.of("visitor","a".repeat(32),"viewed",true,"liked",false,"revision",2)),204,false);
            call("PUT",path,body,204,false);
            assertEquals(0,metrics().path("likes").asInt());
            call("PUT",path,body.replace("a".repeat(32),"b".repeat(32)),204,false);
            assertEquals(2,metrics().path("views").asInt());
            assertEquals(1,metrics().path("likes").asInt());
            when(merchant.uid(eq("Bearer merchant"),anyBoolean())).thenReturn("other");
            assertEquals(0,call("GET","/merchant/workspace",null,200,false).path("offers").size());
        } finally {
            tx.executeWithoutResult(t->db.remove(db.find(SqlPublication.class,910)));
            offers.deleteById(910);
        }
    }
    @Test
    void cityBanners() throws Exception {
        when(merchant.uid(eq("Bearer merchant"),anyBoolean())).thenReturn("banner-owner");
        when(merchant.profile("banner-owner","Bearer merchant")).thenReturn(profile("Banner Shop"));
        var today=BannerController.today();
        var s=new BannerSlot();s.city="Eluru";s.placement="Home";s.slot=2;s.enabled=true;
        tx.executeWithoutResult(t->db.persist(s));
        var draft=new BannerController.Draft(UUID.randomUUID(),"Home",2,today,today.plusDays(1),"data:image/webp;base64,UklGRgAAAABXRUJQ","Ad");
        String path="/merchant/banners?placement=Home&starts="+today+"&ends="+today;
        assertEquals(59,BannerController.price("Stores",today,today));
        assertEquals(1,call("GET",path,null,200,false).path("slots").size());
        for(int i=0;i<2;i++)call("POST","/merchant/banners",json.writeValueAsString(draft),200,false);
        var history=call("GET",path,null,200,false).path("requests");
        assertEquals(1,history.size());assertEquals(198,history.get(0).path("amount").asInt());
        String feed="/banners?city=eluru&placement=Home";
        assertEquals(0,call("GET",feed,null,200,false).size());
        tx.executeWithoutResult(t->db.find(BannerRequest.class,draft.id().toString()).status="Approved");
        assertEquals(1,call("GET",feed,null,200,false).size());
        tx.executeWithoutResult(t->db.find(BannerRequest.class,draft.id().toString()).replacement="replacement");
        assertEquals("replacement",call("GET",feed,null,200,false).get(0).path("image").asString());
        assertEquals(0,call("GET","/banners?city=Other&placement=Home",null,200,false).size());
        assertEquals(0,call("GET","/banners?city=Eluru&placement=Stores",null,200,false).size());
        assertEquals(0,call("GET",path,null,200,false).path("slots").size());
        String target="/merchant/banners/"+draft.id();
        when(merchant.uid(eq("Bearer merchant"),anyBoolean())).thenReturn("other");
        call("DELETE",target,null,404,false);
        assertEquals(1,call("GET",feed,null,200,false).size());
        when(merchant.uid(eq("Bearer merchant"),anyBoolean())).thenReturn("banner-owner");
        call("DELETE",target,null,204,false);
        assertEquals(0,call("GET",feed,null,200,false).size());
        assertEquals(1,call("GET",path,null,200,false).path("slots").size());
        assertEquals(0,call("GET",path,null,200,false).path("requests").size());
        call("DELETE",target,null,404,false);
    }

    private JsonNode metrics() throws Exception {
        return call("GET","/merchant/workspace",null,200,false).path("offers").get(0);
    }

    private JsonNode profile(String name) {
        var profile=json.createObjectNode();
        Map.of("name",name,"description","Local shop","address","Main Road","city","Eluru","category","Electronics",
                "email","shop@example.com","openingTime","09:00","closingTime","18:00")
                .forEach((key,value)->profile.putObject(key).put("stringValue",value));
        profile.putObject("latitude").put("doubleValue",16.7107);
        profile.putObject("longitude").put("doubleValue",81.0952);
        return profile;
    }
    @Test
    void bulkImportsRejectRequestsWithoutImportToken() throws Exception {
        for (String path : List.of("/offers", "/products", "/shops")) {
            assertEquals(403, send("POST", path, "[]", false).statusCode(), path);
        }
    }

    private JsonNode call(String method, String path, String body, int status, boolean product) throws Exception {
        var response=send(method,path,body,product);
        assertEquals(status,response.statusCode(),response.body());
        return response.body().isBlank()?json.nullNode():json.readTree(response.body());
    }
    private HttpResponse<String> send(String method, String path, String body, boolean product) throws Exception {
        var request=HttpRequest.newBuilder(URI.create("http://localhost:"+port+path)).header("Authorization","Bearer merchant");
        if(product) request.header("Idempotency-Key","test-key").header("X-Merchant-Product","1");
        if(body!=null) request.header("Content-Type","application/json");
        return http.send(request.method(method,body==null?HttpRequest.BodyPublishers.noBody():HttpRequest.BodyPublishers.ofString(body)).build(),
                HttpResponse.BodyHandlers.ofString());
    }
    @Autowired AdminController admin;
    @Test
    @org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable(named="FMD_TEST_FIREBASE_READ",matches="true")
    void configuredFirebaseReader() {
        var result=new AdminRecords(jdbc,json).read();
        assertEquals(List.of(),result.get("errors"));
    }
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
    @Test void adminIsolationAndSlots() throws Exception {
        for(String path:List.of("/admin/dashboard","/admin/ads")){
            var req=HttpRequest.newBuilder(URI.create("http://localhost:"+port+path)).header("Authorization","Bearer invalid").build();
            assertEquals(401,HttpClient.newHttpClient().send(req,HttpResponse.BodyHandlers.ofString()).statusCode());
        }
        assertEquals(5,new AdminRecords(jdbc,json).database().size());
        for(boolean enabled:List.of(true,false)){
            admin.change(new AdminController.Change("DashboardTest","Home",2,enabled,null,null,null,false,null));
            assertTrue(json.valueToTree(admin.ads()).path("slots").isArray());
        }
    }
}
