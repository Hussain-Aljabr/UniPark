package com.campus.parking.web;

/** The body of every error response: {"error": "not_found", "message": "Unknown lot: X"}. */
public record ApiError(String error, String message) {
}
