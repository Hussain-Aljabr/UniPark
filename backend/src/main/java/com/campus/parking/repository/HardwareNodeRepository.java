package com.campus.parking.repository;

import com.campus.parking.entity.HardwareNode;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface HardwareNodeRepository extends JpaRepository<HardwareNode, String> {

    // normalizedMac is uppercase hex with no separators ("3076F5E7C254"), so the
    // stored value matches however the admin typed it (colons, dashes, any case).
    @Query("SELECT n FROM HardwareNode n "
            + "WHERE UPPER(REPLACE(REPLACE(n.macAddress, ':', ''), '-', '')) = :normalizedMac")
    List<HardwareNode> findByNormalizedMacAddress(@Param("normalizedMac") String normalizedMac);
}
