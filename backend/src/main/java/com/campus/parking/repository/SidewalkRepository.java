package com.campus.parking.repository;

import com.campus.parking.entity.Sidewalk;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SidewalkRepository extends JpaRepository<Sidewalk, Long> {

    List<Sidewalk> findByParkingLot_LotIdOrderByIdAsc(String lotId);
}
