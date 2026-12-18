package com.deals_app.demo.offers;

import java.util.*;
import java.net.*;
import java.net.http.*;
import java.io.ByteArrayInputStream;
import java.time.*;
import org.springframework.jdbc.core.JdbcTemplate;
import com.google.auth.oauth2.*;
import tools.jackson.databind.*;

final class AdminRecords {
    private static final String MERCHANT="hyperlocal-deals-app";
    private static final Map<String,String> SQL=Map.of(
        "shops", "select s.id,m.uid,s.name,s.category,s.city,s.address,s.description,s.shop_email email,coalesce(nullif(s.public_phone,''),nullif(concat('',s.shop_number),'0')) phone,s.opening_time openingTime,s.closing_time closingTime,s.latitude,s.longitude,s.rating,coalesce(stats.views,0) views,coalesce(stats.likes,0) likes from shops s left join sql_merchant_shop m on m.shop_id=s.id left join (select shop_id as entityId,sum(viewed) as views,sum(liked) as likes from store_engagement group by shop_id) stats on entityId=s.id",
        "products", "select p.id,m.merchant_uid uid,m.request_key as recordKey,p.name,m.brand,p.shopname shop,p.city,p.address,p.category,p.description,p.original_price originalPrice,p.discount_price discountPrice,p.stock,m.created_at createdMs,m.updated_at updatedMs,coalesce(stats.views,0) views,coalesce(stats.likes,0) likes from products p left join published_product m on p.id=m.id left join (select product_id as entityId,sum(viewed) as views,sum(liked) as likes from product_engagement group by product_id) stats on entityId=p.id",
        "offers", "select o.id,m.merchant_uid uid,m.request_key recordKey,o.shop_id shopId,o.shopname shop,o.name,o.city,o.category,o.offer discount,m.offer_type type,o.description,o.stock,o.original_price originalPrice,o.discount_price discountPrice,o.start_date starts,o.end_date ends,o.end_time endTime,m.created_at createdMs,m.updated_at updatedMs,coalesce(stats.views,0) views,coalesce(stats.likes,0) likes from offers o left join sql_publication m on m.id=o.id left join (select offer_id as entityId,sum(viewed) as views,sum(liked) as likes from offer_engagement group by offer_id) stats on entityId=o.id",
        "archive", "select m.id,m.merchant_uid uid,m.request_key recordKey,n.body name,m.offer_type type,n.expires_at expiryMs,m.created_at createdMs from sql_publication m join sql_offer_notice n on n.id=concat('sql-expiry-',m.id) and n.uid=m.merchant_uid left join offers o on o.id=m.id where o.id is null and n.expires_at<=?",
        "notices", "select id,uid,title,body,kind type,seen,created_at createdMs,expires_at expiryMs from sql_offer_notice"
    );
    private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(6)).build();
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private GoogleCredentials credentials;
    AdminRecords(JdbcTemplate jdbc,ObjectMapper json){this.jdbc=jdbc;this.json=json;}

    private synchronized String token() throws Exception {
        if(credentials==null){
            var bytes=Base64.getDecoder().decode(System.getenv("FMD_READER_B64"));
            credentials=ServiceAccountCredentials.fromStream(new ByteArrayInputStream(bytes))
                .createScoped(List.of("https://www.googleapis.com/auth/cloud-platform"));
        }
        credentials.refreshIfExpired();
        return credentials.getAccessToken().getTokenValue();
    }
    private JsonNode request(String url,Object payload)throws Exception{
        var b=HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(15)).header("Authorization","Bearer "+token());
        if(payload!=null)b.header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(payload)));
        var response=http.send(b.build(),HttpResponse.BodyHandlers.ofString());
        if(response.statusCode()!=200)throw new java.io.IOException("Firebase HTTP "+response.statusCode());
        return json.readTree(response.body());
    }
    private static String date(long ms){return ms>0?Instant.ofEpochMilli(ms).toString():null;}
    private List<?> accounts(String project)throws Exception{
        var rows=new ArrayList<Map<String,Object>>();
        String page="";
        do{
            var response=request("https://identitytoolkit.googleapis.com/v1/projects/"+project+
                "/accounts:batchGet?maxResults=1000&fields=users(localId,email,displayName,phoneNumber,emailVerified,createdAt,lastLoginAt,disabled,providerUserInfo(providerId)),nextPageToken"+
                (page.isEmpty()?"":"&nextPageToken="+URLEncoder.encode(page,java.nio.charset.StandardCharsets.UTF_8)),null);
            for(var u:response.path("users")){
                var row=new LinkedHashMap<String,Object>();
                row.put("uid",u.path("localId").asString(""));row.put("name",u.path("displayName").asString(null));
                row.put("email",u.path("email").asString(null));row.put("phone",u.path("phoneNumber").asString(null));
                var providers=new StringJoiner(", ");
                for(var p:u.path("providerUserInfo"))providers.add(p.path("providerId").asString(""));
                row.put("provider",providers.toString());
                row.put("status",u.path("disabled").asBoolean(false)?"Disabled":u.path("emailVerified").asBoolean(false)||u.has("phoneNumber")?"Verified":"Unverified");
                row.put("created",date(u.path("createdAt").asLong(0)));row.put("lastLogin",date(u.path("lastLoginAt").asLong(0)));
                row.put("source","Firebase Auth");rows.add(row);
            }
            page=response.path("nextPageToken").asString("");
        }while(!page.isEmpty());
        return rows;
    }
    private List<?> collection(String name)throws Exception{
        var fields=Arrays.stream("name email phone city description category address openingTime closingTime latitude longitude shopId createdAt updatedAt publishedId brand stock inStock originalPrice discountPrice startsAt endsAt title discount body type read expiresAt".split(" "))
            .map(f->Map.of("fieldPath",f)).toList();
        boolean nested=!name.equals("merchantAccounts");
        var query=Map.of("select",Map.of("fields",fields),"from",List.of(Map.of("collectionId",name,"allDescendants",nested)));
        var response=request("https://firestore.googleapis.com/v1/projects/"+MERCHANT+"/databases/default/documents:runQuery",Map.of("structuredQuery",query));
        var rows=new ArrayList<Map<String,Object>>();
        for(var item:response){
            if(!item.has("document"))continue;
            var doc=item.path("document");
            var path=doc.path("name").asString("").split("/documents/")[1].split("/");
            if(!path[0].equals("merchantAccounts")||path.length!=(nested?4:2)||!path[path.length-2].equals(name))continue;
            var row=new LinkedHashMap<String,Object>();
            row.put("uid",path[1]);row.put("key",path[path.length-1]);row.put("source","Firestore");
            doc.path("fields").properties().forEach(e->{
                var v=e.getValue();
                if(v.has("integerValue"))row.put(e.getKey(),v.path("integerValue").asLong());
                else for(var type:List.of("stringValue","timestampValue","booleanValue","doubleValue"))
                    if(v.has(type))row.put(e.getKey(),v.get(type));
            });
            rows.add(row);
        }
        return rows;
    }
    Map<String,Object> database(){
        var data=new HashMap<String,Object>();
        SQL.forEach((name,sql)->{
            var rows=jdbc.queryForList(sql,name.equals("archive")?new Object[]{System.currentTimeMillis()}:new Object[0]);
            for(var r:rows){
                for(String k:List.of("createdMs","updatedMs","expiryMs")){
                    if(r.remove(k) instanceof Number n)r.put(k.equals("expiryMs")?"endsAt":k.replace("Ms",""),date(n.longValue()));
                }
                for(String k:List.of("starts","ends","endTime","openingTime","closingTime"))
                    if(r.get(k)!=null)r.put(k,r.get(k).toString());
                r.put("source","TiDB");
            }
            data.put(name,rows);
        });
        return data;
    }
    Map<String,Object> read(){
        var data=new HashMap<String,Object>();
        var errors=new ArrayList<String>();
        for(var key:List.of("mysql","merchants","customers","merchantAccounts","offers","products","notifications")){
            try{
                data.put(key,switch(key){
                    case "mysql" -> database();
                    case "merchants" -> accounts(MERCHANT);
                    case "customers" -> accounts("findyrdeal-users");
                    default -> collection(key);
                });
            }catch(Exception e){
                errors.add(key);
                System.err.println("Admin source unavailable: "+key+" "+e.getClass().getSimpleName());
            }
        }
        return Map.of("data",data,"errors",errors);
    }
}
