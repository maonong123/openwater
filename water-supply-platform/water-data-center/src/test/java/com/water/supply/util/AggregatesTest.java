package com.water.supply.util;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class AggregatesTest {

    @Test
    void firstReturnsFirstRowOrNull() {
        assertThat(Aggregates.first(List.of(Map.of("cnt", 1L)))).containsEntry("cnt", 1L);
        assertThat(Aggregates.first(List.of())).isNull();
        assertThat(Aggregates.first(null)).isNull();
    }

    @Test
    void asLongHandlesNullAndTypes() {
        assertThat(Aggregates.asLong(null)).isZero();
        assertThat(Aggregates.asLong(10L)).isEqualTo(10L);
        assertThat(Aggregates.asLong(10)).isEqualTo(10L);
        assertThat(Aggregates.asLong(new BigDecimal("3"))).isEqualTo(3L);
    }

    @Test
    void asDecimalHandlesNullAndLong() {
        assertThat(Aggregates.asDecimal(null)).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(Aggregates.asDecimal(new BigDecimal("1.50"))).isEqualByComparingTo("1.5");
        assertThat(Aggregates.asDecimal(7L)).isEqualByComparingTo("7");
    }
}
