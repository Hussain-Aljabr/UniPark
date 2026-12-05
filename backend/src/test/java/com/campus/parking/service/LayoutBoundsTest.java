package com.campus.parking.service;

import com.campus.parking.dto.Bounds;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class LayoutBoundsTest {

    @Test
    void emptyLayoutHasNoBounds() {
        assertNull(new LayoutBounds().toBounds());
    }

    @Test
    void unrotatedSpotIsCenteredOnItsPosition() {
        Bounds b = new LayoutBounds().addRect(100, 100, 50, 90, 0).toBounds();
        assertEquals(new Bounds(75, 55, 125, 145), b);
    }

    @Test
    void quarterTurnSwapsWidthAndHeight() {
        Bounds b = new LayoutBounds().addRect(100, 100, 50, 90, 90).toBounds();
        assertEquals(new Bounds(55, 75, 145, 125), b);
    }

    @Test
    void negativeAndFullTurnsMatchTheirEquivalents() {
        assertEquals(new LayoutBounds().addRect(0, 0, 50, 90, 90).toBounds(),
                new LayoutBounds().addRect(0, 0, 50, 90, -90).toBounds());
        assertEquals(new LayoutBounds().addRect(0, 0, 50, 90, 0).toBounds(),
                new LayoutBounds().addRect(0, 0, 50, 90, 360).toBounds());
    }

    @Test
    void fortyFiveDegreesUsesTheRotatedCorners() {
        // Corners of a 50x90 rect rotated 45 degrees reach (25+45)/sqrt(2) from the center on each axis.
        double half = (25 + 45) / Math.sqrt(2);
        Bounds b = new LayoutBounds().addRect(0, 0, 50, 90, 45).toBounds();
        assertEquals(-half, b.minX(), 1e-6);
        assertEquals(-half, b.minY(), 1e-6);
        assertEquals(half, b.maxX(), 1e-6);
        assertEquals(half, b.maxY(), 1e-6);
    }

    @Test
    void sidewalkIsPaddedByHalfItsWidthAndBoundsCombine() {
        Bounds b = new LayoutBounds()
                .addSegment(60, 160, 340, 160, 8)
                .addRect(100, 100, 50, 90, 0)
                .toBounds();
        assertEquals(new Bounds(56, 55, 344, 164), b);
    }
}
