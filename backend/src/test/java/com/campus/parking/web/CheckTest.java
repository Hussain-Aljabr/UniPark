package com.campus.parking.web;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CheckTest {

    @Test
    void acceptsIdsAlreadyInUse() {
        for (String id : new String[]{"LOT-EAST", "CCSIT-NORTH EAST", "123", "gg", "ESP-EAST-01", "A", "lot_2.b"}) {
            assertEquals(id, Check.pathId(id, "lotId", 64));
        }
    }

    @Test
    void rejectsIdsThatBreakUrlsOrAreBlank() {
        for (String id : new String[]{"a/b", "a?b", "a#b", "a%20b", " lead", "trail ", "", "   ", "é"}) {
            assertThrows(ApiException.class, () -> Check.pathId(id, "lotId", 64), id);
        }
        assertThrows(ApiException.class, () -> Check.pathId(null, "lotId", 64));
    }

    @Test
    void rejectsIdsOverTheColumnLength() {
        assertThrows(ApiException.class, () -> Check.pathId("x".repeat(65), "lotId", 64));
        assertEquals(64, Check.pathId("x".repeat(64), "lotId", 64).length());
    }

    @Test
    void numericChecksLetNullThrough() {
        Check.finite(null, "x");
        Check.positive(null, "w");
        Check.range(null, "lat", -90, 90);
        assertThrows(ApiException.class, () -> Check.positive(0.0, "w"));
        assertThrows(ApiException.class, () -> Check.range(91.0, "lat", -90, 90));
        assertThrows(ApiException.class, () -> Check.finite(Double.NaN, "x"));
    }
}
