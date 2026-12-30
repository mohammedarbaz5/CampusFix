package com.campusfix;

import java.time.*;
import java.time.temporal.ChronoUnit;
import java.util.*;

// Calendar dates are inclusive in the API. All database bounds are half-open UTC intervals.
record PredictLiteQuery(LocalDate from, LocalDate to, int riskDays, Bucket bucket,
                        String department, String building, String floor, String room, String category,
                        String staffScope, String search, String risk, String sort, int page, int size,
                        Level level, LocalDate today) {
    enum Bucket { DAILY, WEEKLY, MONTHLY }
    enum Level { BUILDING, FLOOR, ROOM, SPECIFIC }
    static final Set<String> FILTERS = Set.of("days","from","to","bucket","department","building","floor","room","category");

    LocalDate riskStart() { return today.minusDays(riskDays-1); }
    LocalDate previousStart() { return from.minusDays(ChronoUnit.DAYS.between(from,to)+1); }
    long offset() { return (long)page * size; }

    static PredictLiteQuery parse(Map<String,String> in, int riskDays, String staffScope, String... extras) {
        var allowed = new HashSet<>(FILTERS);
        Collections.addAll(allowed,extras);
        in.forEach((key,value) -> {
            if (!allowed.contains(key) || value.isBlank() || value.length()>200 || value.chars().anyMatch(Character::isISOControl))
                throw ApiError.bad("Check the filter names and values.");
        });
        var today = LocalDate.now(ZoneOffset.UTC);
        try {
            LocalDate from, to;
            if (in.containsKey("from") || in.containsKey("to")) {
                from = LocalDate.parse(in.getOrDefault("from",""));
                to = LocalDate.parse(in.getOrDefault("to",""));
                if (in.containsKey("days") || from.isAfter(to) || to.isAfter(today) ||
                    from.getYear()<1 || ChronoUnit.DAYS.between(from,to)>=366)
                    throw ApiError.bad("Select up to 366 days ending on or before today (UTC).");
            } else {
                int days = Integer.parseInt(in.getOrDefault("days",String.valueOf(riskDays)));
                if (days!=riskDays && days!=7 && days!=30 && days!=90)
                    throw ApiError.bad("Select 7, 30 or 90 days, or a date range.");
                from = today.minusDays(days-1);
                to = today;
            }
            int page = Integer.parseInt(in.getOrDefault("page","0"));
            int size = Integer.parseInt(in.getOrDefault("size","10"));
            String sort = in.getOrDefault("sort","risk");
            if (page<0 || size<1 || size>100 || !Set.of("risk","count","latest","location").contains(sort))
                throw ApiError.bad("Check the page, size and sort order.");
            String department = in.get("department");
            if (staffScope!=null && department!=null && !staffScope.equals(department)) throw ApiError.denied();
            String risk = in.get("risk");
            if (risk!=null) MaintenanceRisk.valueOf(risk);
            return new PredictLiteQuery(from,to,riskDays,Bucket.valueOf(in.getOrDefault("bucket","DAILY")),
                department,in.get("building"),in.get("floor"),in.get("room"),in.get("category"),staffScope,
                in.getOrDefault("q","").strip().toLowerCase(Locale.ROOT),risk,sort,page,size,
                Level.valueOf(in.getOrDefault("level","ROOM")),today);
        } catch (DateTimeException | IllegalArgumentException ex) {
            throw ApiError.bad("Check the dates, interval and filter values.");
        }
    }
}
