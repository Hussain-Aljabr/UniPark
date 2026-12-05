package com.campus.parking.dto;

/** Body of POST /api/admin/campuses (id + name) and PUT /api/admin/campuses/{id} (name). */
public record CampusRequest(String id, String name) {
}
