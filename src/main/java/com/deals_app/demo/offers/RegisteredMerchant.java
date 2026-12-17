package com.deals_app.demo.offers;

import com.google.auth.oauth2.TokenVerifier;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.Base64;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.*;

/** Uses the merchant's ID token and the same owner-only shop rules as the website. */
@Component
class RegisteredMerchant {
    private final ObjectMapper json;
    private final String project, database;
    private final TokenVerifier verifier;
    private final boolean emulator;
    private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    RegisteredMerchant(ObjectMapper json,@Value("${merchant.project:hyperlocal-deals-app}") String project,
                       @Value("${merchant.database:default}") String database) {
        this.json=json;this.project=project;this.database=database;
        emulator=project.startsWith("demo-") && "127.0.0.1:8085".equals(System.getenv("FIRESTORE_EMULATOR_HOST"))
            && "127.0.0.1:9099".equals(System.getenv("FIREBASE_AUTH_EMULATOR_HOST"));
        verifier=TokenVerifier.newBuilder().setAudience(project).setIssuer("https://securetoken.google.com/"+project)
            .setCertificatesLocation("https://www.googleapis.com/robot/v1/metadata/x509/securetoken@system.gserviceaccount.com").build();
    }
    String uid(String header,boolean verified) {
        if(header==null || !header.startsWith("Bearer "))throw denied();
        String token=header.substring(7);
        try {
            if(!emulator) verifier.verify(token);
            JsonNode claims=json.readTree(Base64.getUrlDecoder().decode(token.split("\\.")[1]));
            String uid=claims.path("sub").asString("");
            if(!project.equals(claims.path("aud").asString("")) || !("https://securetoken.google.com/"+project).equals(claims.path("iss").asString(""))
                || uid.isBlank() || uid.length()>128 || uid.contains("/") || claims.path("exp").asLong(0)<=System.currentTimeMillis()/1000)throw denied();
            if(verified&&!claims.path("email_verified").asBoolean(false))throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Verify your email before publishing.");
            return uid;
        } catch(ResponseStatusException e){throw e;}catch(Exception e){throw denied();}
    }
    private ResponseStatusException denied(){return new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Please sign in again.");}
    JsonNode profile(String uid,String token)throws Exception{
        String prefix=emulator?"http://127.0.0.1:8085":"https://firestore.googleapis.com";
        var uri=new URI(prefix+"/v1/projects/"+project+"/databases/"+database+"/documents/merchantAccounts/"+java.net.URLEncoder.encode(uid,java.nio.charset.StandardCharsets.UTF_8));
        var request=HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(12)).header("Authorization",token).GET().build();
        var result=http.send(request,HttpResponse.BodyHandlers.ofString());
        if(result.statusCode()==404)throw OfferTerms.invalid("Complete your shop profile.");
        if(result.statusCode()==401||result.statusCode()==403)throw denied();
        if(result.statusCode()!=200)throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Unable to load the registered shop. Please retry.");
        return json.readTree(result.body()).path("fields");
    }
    String photo(JsonNode profile,String uid,String header)throws Exception{
        String inline=profile.path("imageData").path("stringValue").asString("");
        if(!inline.isEmpty())return MerchantFeed.image(inline);
        String path=profile.path("imagePath").path("stringValue").asString("");
        if(!path.startsWith("merchants/"+uid+"/shop/"))throw OfferTerms.invalid("Update your registered shop photo.");
        String host=emulator?"http://127.0.0.1:9199":"https://firebasestorage.googleapis.com";
        String bucket=emulator?project+".appspot.com":project+".firebasestorage.app";
        String url=host+"/v0/b/"+bucket+"/o/"+java.net.URLEncoder.encode(path,java.nio.charset.StandardCharsets.UTF_8)+"?alt=media";
        var request=HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(10)).header("Authorization","Firebase "+header.substring(7)).GET().build();
        var result=http.send(request,HttpResponse.BodyHandlers.ofInputStream());
        try(var stream=result.body()){
            String mime=result.headers().firstValue("Content-Type").orElse("");
            if(result.statusCode()!=200||!java.util.Set.of("image/jpeg","image/png","image/webp").contains(mime))throw OfferTerms.invalid("Unable to load the registered shop photo.");
            byte[] bytes=stream.readNBytes(5242881);
            if(bytes.length>5242880)throw OfferTerms.invalid("The shop photo is too large.");
            return "data:"+mime+";base64,"+Base64.getEncoder().encodeToString(bytes);
        }
    }
}
