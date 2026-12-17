package com.deals_app.demo.offers;

import java.time.*;
import java.util.Map;

/** Expiry limits customer visibility. Only an explicit merchant deletion removes a publication. */
final class OfferScheduler {
    static final ZoneId INDIA=ZoneId.of("Asia/Kolkata");
    static boolean active(Object row,ZonedDateTime now) {
        if(row instanceof Offers o) return active(o.getStartDate(),o.getEndDate(),o.getEndTime(),now);
        if(!(row instanceof Map<?,?> map)) return false;
        try {
            return active(date(map.get("startDate")),date(map.get("endDate")),
                map.get("endTime")==null ? null : LocalTime.parse(map.get("endTime").toString()), now);
        } catch(DateTimeException ex){return false;}
    }
    private static LocalDate date(Object value){return value==null?null:LocalDate.parse(value.toString());}
    private static boolean active(LocalDate start,LocalDate end,LocalTime time,ZonedDateTime now) {
        var today=now.toLocalDate();
        if(start!=null && today.isBefore(start))return false;
        return end==null || end.isAfter(today) || (end.equals(today) && (time==null || now.toLocalTime().isBefore(time)));
    }
}
