package com.werkhaus.velvet.venue.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.werkhaus.velvet.common.error.ApiException;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class TableLayoutTest {

    final Venue venue = new Venue(UUID.randomUUID(), "Lune", "lune", "Africa/Cairo", 80);
    final Area terrace = new Area(venue, "Terrace", AreaType.TERRACE, 0);
    final Area indoor = new Area(venue, "Indoor", AreaType.INDOOR, 1);

    static BigDecimal d(String v) {
        return new BigDecimal(v);
    }

    @Test
    void placesATableAndNormalisesItsValues() {
        DiningTable t = new DiningTable(terrace, "T1", 2, 4, 0);
        assertThat(t.isPlaced()).isFalse();
        t.place(d("10.123"), d("20"), d("8"), d("12.5"), TableShape.ROUND, -45);
        assertThat(t.isPlaced()).isTrue();
        assertThat(t.getPosX()).isEqualByComparingTo("10.12");
        assertThat(t.getHeight()).isEqualByComparingTo("12.50");
        assertThat(t.getShape()).isEqualTo(TableShape.ROUND);
        assertThat(t.getRotation()).isEqualTo(315);
    }

    @Test
    void aTableMustLieInsideThePlan() {
        DiningTable t = new DiningTable(terrace, "T1", 2, 4, 0);
        assertThatThrownBy(() -> t.place(d("95"), d("10"), d("8"), d("8"), TableShape.SQUARE, 0))
                .isInstanceOf(ApiException.class).hasMessageContaining("T1");
        assertThatThrownBy(() -> t.place(d("10"), d("10"), d("0.5"), d("8"), TableShape.SQUARE, 0))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> t.place(d("10"), d("10"), d("8"), d("61"), TableShape.SQUARE, 0))
                .isInstanceOf(ApiException.class);
        assertThat(t.isPlaced()).isFalse();
    }

    @Test
    void movingToAnotherAreaTakesTheTableOffThePlan() {
        DiningTable t = new DiningTable(terrace, "T1", 2, 4, 0);
        t.place(d("10"), d("10"), d("8"), d("8"), TableShape.SQUARE, 90);
        t.moveTo(terrace);
        assertThat(t.isPlaced()).isTrue();
        t.moveTo(indoor);
        assertThat(t.isPlaced()).isFalse();
        assertThat(t.getRotation()).isZero();
    }
}
