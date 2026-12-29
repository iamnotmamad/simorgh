package com.simorgh.ui.benchmark

import com.simorgh.proto.ValueSeries
import org.junit.Assert.assertEquals
import org.junit.Test

class GetAggregationValueTest {

    private val valueSeries: ValueSeries = ValueSeries.newBuilder()
        .setMin(1.25)
        .setMax(9.75)
        .setAvg(4.5)
        .setMedium(6.25)
        .build()

    @Test
    fun getAggregationValue_avg_returnsAvgField() {
        assertEquals(
            4.5,
            getAggregationValue(valueSeries, Aggregation.AVG),
            0.000_001,
        )
    }

    @Test
    fun getAggregationValue_median_returnsMediumField() {
        assertEquals(
            6.25,
            getAggregationValue(valueSeries, Aggregation.MEDIAN),
            0.000_001,
        )
    }

    @Test
    fun getAggregationValue_min_returnsMinField() {
        assertEquals(
            1.25,
            getAggregationValue(valueSeries, Aggregation.MIN),
            0.000_001,
        )
    }

    @Test
    fun getAggregationValue_max_returnsMaxField() {
        assertEquals(
            9.75,
            getAggregationValue(valueSeries, Aggregation.MAX),
            0.000_001,
        )
    }
}
