package com.campus.parking.controller;

import com.campus.parking.entity.Campus;
import com.campus.parking.repository.CampusRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Read-only list of campuses (e.g. "East", "West") — used by the admin
 * lot form's campus dropdown and by the driver dashboard's settings menu
 * (preferred-campus radio buttons, stored locally on the device).
 */
@RestController
@RequestMapping("/api/campuses")
public class CampusController {

    private final CampusRepository campusRepository;

    @Autowired
    public CampusController(CampusRepository campusRepository) {
        this.campusRepository = campusRepository;
    }

    @GetMapping
    public List<Campus> getAllCampuses() {
        return campusRepository.findAll();
    }
}
