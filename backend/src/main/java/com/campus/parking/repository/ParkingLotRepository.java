package com.campus.parking.repository;

import com.campus.parking.entity.ParkingLot;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ParkingLotRepository extends JpaRepository<ParkingLot, String> {

    long countByCampus_Id(String campusId);
}
