package com.deals_app.demo.offers;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class OfferService {

    @Autowired
    private OfferRepository repo;

    @Autowired
    private NotificationService notificationService;

    @jakarta.persistence.PersistenceContext
    private jakarta.persistence.EntityManager db;

    public List<Offers> addOffers(List<Offers> prod) {

        if (!prod.isEmpty() && !db.createQuery(
                        "select p.id from SqlPublication p where p.id in :ids",
                        Integer.class)
                .setParameter("ids",
                        prod.stream().map(Offers::getId).toList())
                .setMaxResults(1)
                .getResultList().isEmpty())

            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.CONFLICT,
                    "Use the signed-in merchant editor to change a published offer."
            );

        List<Offers> savedProducts = repo.saveAll(prod);

        for (Offers product : savedProducts) {

            System.out.println("Sending notification for: "
                    + product.getName());

            notificationService.sendNewOfferNotification(product);
        }
        System.out.println("ProductService addProducts called");
        return savedProducts;
    }

    public List<Offers> inCity(String city) {
        return repo.inCity(city);
    }

    public List<String> cities() {
        return repo.cities();
    }

    public List<Offers> getAllOffers() {
        return repo.findAll();
    }
}