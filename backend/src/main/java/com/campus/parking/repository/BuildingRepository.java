package com.campus.parking.repository;

import com.campus.parking.entity.Building;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BuildingRepository extends JpaRepository<Building, Long> {

    List<Building> findByParkingLot_LotIdOrderByIdAsc(String lotId);
}
