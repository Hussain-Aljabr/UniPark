package com.campus.parking.web;

import java.util.regex.Pattern;

/** Small request-validation helpers. Each failure throws a 400 {@link ApiException}. */
public final class Check {

    /**
     * IDs that appear in URL paths (lotId, nodeId, campus id): letters,
     * digits, space, '-', '_' and '.', and no leading/trailing space.
     * No '/', '?', '#' or '%', which would break the routes they're used in.
     */
    private static final Pattern PATH_ID = Pattern.compile("[A-Za-z0-9_.\\-]([A-Za-z0-9 _.\\-]*[A-Za-z0-9_.\\-])?");

    private Check() {
    }

    public static <T> T required(T value, String field) {
        if (value == null || (value instanceof String str && str.isBlank())) {
            throw ApiException.badRequest(field + " is required");
        }
        return value;
    }

    public static String pathId(String value, String field, int maxLength) {
        required(value, field);
        if (value.length() > maxLength) {
            throw ApiException.badRequest(field + " must be at most " + maxLength + " characters");
        }
        if (!PATH_ID.matcher(value).matches()) {
            throw ApiException.badRequest(field + " may contain only letters, digits, spaces, '-', '_' and '.'"
                    + " and must not start or end with a space");
        }
        return value;
    }

    /** Null passes (field not being set); otherwise trimmed length is checked. */
    public static String maxLength(String value, String field, int maxLength) {
        if (value != null && value.length() > maxLength) {
            throw ApiException.badRequest(field + " must be at most " + maxLength + " characters");
        }
        return value;
    }

    /** Null passes; otherwise must be a finite number. */
    public static Double finite(Double value, String field) {
        if (value != null && !Double.isFinite(value)) {
            throw ApiException.badRequest(field + " must be a finite number");
        }
        return value;
    }

    /** Null passes; otherwise must be finite and greater than zero. */
    public static Double positive(Double value, String field) {
        finite(value, field);
        if (value != null && value <= 0) {
            throw ApiException.badRequest(field + " must be greater than 0");
        }
        return value;
    }

    /** Null passes; otherwise must lie within [min, max]. */
    public static Double range(Double value, String field, double min, double max) {
        finite(value, field);
        if (value != null && (value < min || value > max)) {
            throw ApiException.badRequest(field + " must be between " + min + " and " + max);
        }
        return value;
    }

    /** Null passes; otherwise must be zero or more. */
    public static Integer nonNegative(Integer value, String field) {
        if (value != null && value < 0) {
            throw ApiException.badRequest(field + " must not be negative");
        }
        return value;
    }
}
