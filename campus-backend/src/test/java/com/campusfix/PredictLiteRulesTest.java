package com.campusfix;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class PredictLiteRulesTest {
    @Test void thresholds() {
        var settings=new PredictLiteProperties(true,30,2,2,4,6,5);
        assertThat(List.of(0,1,2,3,4,5,6,10).stream().map(n->settings.classify(n).name()))
            .containsExactly("LOW","LOW","MODERATE","MODERATE","HIGH","HIGH","CRITICAL","CRITICAL");
        assertThatThrownBy(()->new PredictLiteProperties(true,30,2,2,2,6,5)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->new PredictLiteProperties(true,30,2,3,5,4,5)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->new PredictLiteProperties(true,30,1,2,4,6,5)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->new PredictLiteProperties(true,0,2,2,4,6,5)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(()->new PredictLiteProperties(true,30,2,2,4,6,-1)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test void comparisonAndCalendar() {
        assertThat(ComplaintTrend.compare(8,4,5)).isEqualTo(new ComplaintTrend(8,4,"INCREASING",100.0));
        assertThat(ComplaintTrend.compare(0,4,5)).isEqualTo(new ComplaintTrend(0,4,"DECREASING",-100.0));
        assertThat(ComplaintTrend.compare(21,20,5).direction()).isEqualTo("STABLE");
        assertThat(ComplaintTrend.compare(2,0,5)).isEqualTo(new ComplaintTrend(2,0,"INSUFFICIENT_DATA",null));
        var q=PredictLiteQuery.parse(Map.of("from","2024-02-29","to","2024-03-01"),30,null);
        assertThat(q.previousStart()).isEqualTo("2024-02-27");
        assertThat(q.riskStart()).isEqualTo(q.today().minusDays(29));
    }
}
