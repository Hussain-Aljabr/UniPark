package com.campus.parking.service;

import com.campus.parking.dto.Bounds;

/**
 * Accumulates the tight axis-aligned box around rotated rectangles and
 * thick line segments, using the same conventions the front end draws
 * with: a rectangle is centered on (cx, cy) and rotated by rotationDeg
 * degrees around that center (SVG {@code rotate(r cx cy)}, which turns
 * clockwise on screen because SVG's y axis points down).
 */
public final class LayoutBounds {

    private double minX = Double.POSITIVE_INFINITY;
    private double minY = Double.POSITIVE_INFINITY;
    private double maxX = Double.NEGATIVE_INFINITY;
    private double maxY = Double.NEGATIVE_INFINITY;

    public LayoutBounds addRect(double cx, double cy, double width, double height, double rotationDeg) {
        double rad = Math.toRadians(rotationDeg);
        double cos = Math.abs(Math.cos(rad));
        double sin = Math.abs(Math.sin(rad));
        // Half-extents of the rotated rectangle's bounding box.
        double halfX = (width / 2) * cos + (height / 2) * sin;
        double halfY = (width / 2) * sin + (height / 2) * cos;
        include(cx - halfX, cy - halfY);
        include(cx + halfX, cy + halfY);
        return this;
    }

    /**
     * A segment drawn with the given stroke width. Padded by half the width
     * on every side, which covers any stroke linecap.
     */
    public LayoutBounds addSegment(double x1, double y1, double x2, double y2, double width) {
        double pad = width / 2;
        include(Math.min(x1, x2) - pad, Math.min(y1, y2) - pad);
        include(Math.max(x1, x2) + pad, Math.max(y1, y2) + pad);
        return this;
    }

    /** The accumulated box, or null if nothing was added. */
    public Bounds toBounds() {
        if (minX > maxX) {
            return null;
        }
        return new Bounds(round(minX), round(minY), round(maxX), round(maxY));
    }

    private void include(double x, double y) {
        minX = Math.min(minX, x);
        minY = Math.min(minY, y);
        maxX = Math.max(maxX, x);
        maxY = Math.max(maxY, y);
    }

    // Trims floating-point noise like 89.99999999999999 from rotated sizes.
    private static double round(double v) {
        return Math.round(v * 1e6) / 1e6;
    }
}
