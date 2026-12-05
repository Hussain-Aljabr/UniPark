package com.campus.parking.entity;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * A physical campus a parking lot belongs to (e.g. "East", "West"). Small,
 * fixed reference data — no admin CRUD UI for it, just seeded rows.
 */
@Entity
@Table(name = "campuses")
// This is a @ManyToOne(fetch = LAZY) target (ParkingLot.campus), so Jackson
// may be handed a Hibernate proxy subclass instead of a plain Campus — same
// fix as ParkingLot/HardwareNode use for the same reason.
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class Campus {

    @Id
    @Column(name = "id", length = 32)
    private String id; // e.g. "EAST", "WEST"

    @Column(name = "name", length = 128, nullable = false)
    private String name; // e.g. "East Campus"

    protected Campus() {
        // JPA
    }

    public Campus(String id, String name) {
        this.id = id;
        this.name = name;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }
}
