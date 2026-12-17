package com.deals_app.demo.offers;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.Map;
import java.util.Objects;
import org.slf4j.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.event.TransactionalEventListener;
import tools.jackson.databind.ObjectMapper;

@Service
public class NotificationService {
    record NewOffer(Offers product) {}
    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
    private final ObjectProvider<FirebaseApp> firebase;
    private final ObjectMapper json;
    private final TaskExecutor executor;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
    private GoogleCredentials credentials;

    public NotificationService(ObjectProvider<FirebaseApp> firebase, ObjectMapper json,
                               @Qualifier("applicationTaskExecutor") TaskExecutor executor) {
        this.firebase = firebase;
        this.json = json;
        this.executor = executor;
    }
    @TransactionalEventListener
    void onPublication(NewOffer event) { sendNewOfferNotification(event.product()); }

    public void sendNewOfferNotification(Offers product) {
        executor.execute(() -> {
            try {
                send(product, false);
                log.info("FCM accepted offer {}",product.getId());
            } catch(Exception e) {
                if(e instanceof InterruptedException) Thread.currentThread().interrupt();
                log.error("FCM request failed for offer {}",product.getId(),e);
            }
        });
    }

    private synchronized String accessToken() throws java.io.IOException {
        if(credentials==null) credentials=GoogleCredentials.getApplicationDefault()
                .createScoped("https://www.googleapis.com/auth/firebase.messaging");
        credentials.refreshIfExpired();
        return credentials.getAccessToken().getTokenValue();
    }

    void send(Offers product, boolean validateOnly) throws Exception {
        var app=firebase.getObject();
        var message=Map.of("topic","new_offers",
                "notification",Map.of("title","New offer at "+product.getShopname(),"body",product.getOffer()+" on "+product.getName()),
                "android",Map.of("priority","HIGH","notification",Map.of("channel_id","new_offers","tag","offer-"+product.getId())),
                "data",Map.of("offerId",String.valueOf(product.getId()),"category",Objects.toString(product.getCategory(),"")));
        var uri=URI.create("https://fcm.googleapis.com/v1/projects/"+app.getOptions().getProjectId()+"/messages:send");
        var request=HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(20))
                .header("Authorization","Bearer "+accessToken()).header("Content-Type","application/json")
                .header("Accept-Encoding","identity")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(Map.of("message",message,"validate_only",validateOnly)))).build();
        var result=http.send(request,HttpResponse.BodyHandlers.ofString());
        if(result.statusCode()!=200)throw new java.io.IOException("FCM HTTP "+result.statusCode()+": "+json.readTree(result.body()).path("error").path("status").asString("unknown"));
    }
}
