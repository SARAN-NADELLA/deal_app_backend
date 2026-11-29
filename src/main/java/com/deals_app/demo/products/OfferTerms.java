package com.deals_app.demo.products;

import tools.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import org.springframework.core.io.ClassPathResource;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;
import java.util.*;
import java.math.*;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;

@Component
public class OfferTerms {
    public record Spec(String name,String template,List<String> fields) {}
    public record Catalog(List<String> categories,double rating,double distance,List<Spec> types) {}
    public record Result(String offer,Double originalPrice,Double discountPrice) {}
    final Catalog catalog;
    static final Set<String> numbers=Set.of("percent","amount","price","min","max","buy","free","quantity","item","threshold","value","months","original");
    public OfferTerms(ObjectMapper mapper) throws Exception {
        try(var stream=new ClassPathResource("offer-catalog.json").getInputStream()){catalog=mapper.readValue(stream,Catalog.class);}
    }
    static ResponseStatusException invalid(String reason){return new ResponseStatusException(HttpStatus.BAD_REQUEST,reason);}
    static String text(String s,int max,String label){if(s==null||s.isBlank()||s.length()>max)throw invalid("Check "+label+".");return s.trim();}
    static BigDecimal number(String s){
        if(s==null||!s.matches("[0-9]{1,10}(\\.[0-9]{1,2})?"))throw invalid("Enter a valid positive number.");
        var n=new BigDecimal(s);if(n.signum()<=0||n.compareTo(BigDecimal.valueOf(1_000_000_000L))>0)throw invalid("Number outside supported range.");return n;
    }
    static String format(BigDecimal n){
        String[] p=n.stripTrailingZeros().toPlainString().split("\\.");
        String s=p[0]; if(s.length()>3){String lead=s.substring(0,s.length()-3);s=lead.replaceAll("(\\d)(?=(\\d{2})+$)","$1,")+","+s.substring(s.length()-3);}
        return s+(p.length>1?"."+p[1]:"");
    }
    public Result calculate(String type,boolean single,Map<String,String> v){
        Spec spec=catalog.types.stream().filter(s->s.name.equals(type)).findFirst().orElseThrow(()->invalid("Select an offer type."));
        if(v==null)throw invalid("Offer details are required.");
        Set<String> allowed=new HashSet<>(spec.fields);
        if(single&&Set.of("Percentage Discount","Flat Amount Discount","Fixed Offer Price").contains(type))allowed.add("original");
        if(!allowed.containsAll(v.keySet()))throw invalid("Unexpected offer details.");
        Map<String,String> display=new HashMap<>();Map<String,BigDecimal> amounts=new HashMap<>();
        for(String k:allowed){
            if(k.equals("original")&&type.equals("Fixed Offer Price")&&(v.get(k)==null||v.get(k).isBlank()))continue;
            String raw=text(v.get(k),500,k);display.put(k,raw);
            if(numbers.contains(k)){
                var n=number(raw);amounts.put(k,n);display.put(k,format(n));
                if((Set.of("percent","min","max").contains(k)||k.equals("value")&&("%".equals(v.get("unit"))||"%".equals(v.get("quantityUnit"))))&&n.doubleValue()>100)throw invalid("Percentage exceeds 100.");
                if(Set.of("buy","free","quantity","months","item").contains(k)&&n.stripTrailingZeros().scale()>0)throw invalid("Use a whole number for "+k+".");
            }
        }
        if(type.equals("Discount Range")&&amounts.get("min").compareTo(amounts.get("max"))>0)throw invalid("Invalid discount range.");
        if(type.equals("Slab-Based Discount")){
            var lines=v.get("slabs").trim().split("\\R"); double previous=0;if(lines.length<2)throw invalid("Add at least two tiers.");
            for(String line:lines){var pair=line.trim().replaceFirst("%$","").split(":");if(pair.length!=2)throw invalid("Use threshold:percentage.");double threshold=number(pair[0].trim()).doubleValue();if(threshold<=previous||number(pair[1].trim()).doubleValue()>100)throw invalid("Invalid tier.");previous=threshold;}
        }
        for(String k:List.of("code","charge","finance","service"))if(display.containsKey(k))display.put(k,display.get(k).toUpperCase(Locale.ROOT));
        if(amounts.containsKey("item")){int i=amounts.get("item").intValue();String suffix=i%100>=11&&i%100<=13?"TH":switch(i%10){case 1->"ST";case 2->"ND";case 3->"RD";default->"TH";}; display.put("ordinal",i+suffix);}
        if(amounts.containsKey("percent"))display.put("remaining",format(BigDecimal.valueOf(100).subtract(amounts.get("percent"))));
        if(type.equals("Cashback")){if(!Set.of("₹","%").contains(v.get("unit")))throw invalid("Invalid cashback unit.");display.put("value",v.get("unit").equals("₹")?"₹"+display.get("value"):display.get("value")+"%");}
        if(type.equals("Extra Quantity")){if(!Set.of("%","units").contains(v.get("quantityUnit")))throw invalid("Invalid quantity unit.");display.put("value",display.get("value")+(v.get("quantityUnit").equals("%")?"%":" UNITS"));}
        String generated=spec.template;for(var e:display.entrySet())generated=generated.replace("{"+e.getKey()+"}",e.getValue());
        BigDecimal orig=amounts.get("original"), price=single&&type.equals("Fixed Offer Price")?amounts.get("price"):null;
        if(orig!=null&&type.equals("Flat Amount Discount"))price=orig.subtract(amounts.get("amount"));
        if(orig!=null&&type.equals("Percentage Discount"))price=orig.multiply(BigDecimal.valueOf(100).subtract(amounts.get("percent"))).movePointLeft(2).setScale(2,RoundingMode.HALF_UP);
        if(price!=null&&(price.signum()<0||orig!=null&&price.compareTo(orig)>0))throw invalid("Invalid discounted price.");
        return new Result(generated,orig==null?null:orig.doubleValue(),price==null?null:price.doubleValue());
    }
}