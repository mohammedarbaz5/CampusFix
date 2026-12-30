package com.campusfix;

import java.time.*;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import com.campusfix.ComplaintAnalysisRepository.Aggregate;

record ComplaintTrend(long current, long previous, String direction, Double percentageChange) {
    static ComplaintTrend compare(long current, long previous, double tolerance) {
        if (previous==0) return new ComplaintTrend(current,0,"INSUFFICIENT_DATA",null);
        double change=100.0*(current-previous)/previous;
        String direction=Math.abs(change)<=tolerance ? "STABLE" : change>0 ? "INCREASING" : "DECREASING";
        return new ComplaintTrend(current,previous,direction,Math.round(change*100)/100.0);
    }

    record Point(LocalDate date, long count) {}
    record Series(ComplaintTrend comparison, LocalDate previousFrom, LocalDate previousTo, List<Point> points) {}

    static Series series(PredictLiteQuery q, List<Aggregate> rows, double tolerance) {
        Map<String,Long> buckets=new HashMap<>();
        for (var row:rows) if (row.dimension().equals("bucket")) buckets.put(row.key(),row.current());
        var total=rows.stream().filter(r->r.dimension().equals("total")).findFirst().orElseThrow();
        var points=new ArrayList<Point>();
        LocalDate date=switch(q.bucket()) {
            case DAILY -> q.from();
            case WEEKLY -> q.from().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
            case MONTHLY -> q.from().withDayOfMonth(1);
        };
        while (!date.isAfter(q.to())) {
            points.add(new Point(date.isBefore(q.from()) ? q.from() : date,buckets.getOrDefault(date.toString(),0L)));
            date=switch(q.bucket()) {
                case DAILY -> date.plusDays(1);
                case WEEKLY -> date.plusWeeks(1);
                case MONTHLY -> date.plusMonths(1);
            };
        }
        return new Series(compare(total.current(),total.previous(),tolerance),q.previousStart(),q.from().minusDays(1),points);
    }
}
