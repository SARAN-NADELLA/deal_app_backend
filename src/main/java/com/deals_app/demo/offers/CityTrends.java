package com.deals_app.demo.offers;

import jakarta.persistence.EntityManager;
import org.springframework.web.bind.annotation.*;
import org.springframework.transaction.annotation.Transactional;
import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;

@RestController
class CityTrends {
    private final EntityManager db;
    CityTrends(EntityManager db) { this.db=db; }

    record Trend(int id, double popularity, double freshness) {}

    @GetMapping("/offers/trending")
    @Transactional(readOnly=true)
    public List<Trend> trending(@RequestParam String city) {
        if(city.isBlank()) return List.of();
        var now=ZonedDateTime.now(ZoneId.of("Asia/Kolkata"));
        var today=now.toLocalDate();
        var rows=db.createQuery("""
            select o.id, o.startDate,
                   sum(case when e.viewed=true then 1 else 0 end),
                   sum(case when e.liked=true then 1 else 0 end)
            from Offers o left join OfferEngagement e on e.offer=o
            where lower(trim(o.city))=lower(:city)
              and (o.startDate is null or o.startDate<=:today)
              and (o.endDate>:today or (o.endDate=:today and (o.endTime is null or o.endTime>:clock)))
              and (o.stock is null or o.stock>0)
            group by o.id,o.startDate
            """,Object[].class)
            .setParameter("city",city.strip()).setParameter("today",today)
            .setParameter("clock",now.toLocalTime()).getResultList();
        // Temper large merchants' lifetime totals and keep a single tap from dominating.
        double peak=Math.log1p(10);
        var scores=new ArrayList<Trend>();
        for(var row:rows) {
            long days=row[1]==null ? 30 : ChronoUnit.DAYS.between((LocalDate)row[1],today);
            double raw=Math.log1p((Long)row[2]+3.0*(Long)row[3]);
            peak=Math.max(peak,raw);
            scores.add(new Trend((Integer)row[0],raw,Math.pow(0.5,days/7.0)));
        }
        final double scale=peak;
        return scores.stream().map(t->new Trend(t.id,t.popularity/scale,t.freshness))
            .sorted(Comparator.comparingDouble((Trend t)->15*t.popularity+10*t.freshness)
                .reversed().thenComparingInt(Trend::id)).toList();
    }
}
