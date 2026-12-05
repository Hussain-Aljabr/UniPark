package com.campus.parking.dto;

/** Axis-aligned box in canvas units, e.g. for an SVG viewBox. */
public record Bounds(double minX, double minY, double maxX, double maxY) {
}
