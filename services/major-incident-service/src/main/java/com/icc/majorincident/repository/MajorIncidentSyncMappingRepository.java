package com.icc.majorincident.repository;

import com.icc.majorincident.entity.MajorIncidentSyncMapping;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface MajorIncidentSyncMappingRepository extends JpaRepository<MajorIncidentSyncMapping, Long> {

    Optional<MajorIncidentSyncMapping> findBySnSysId(String snSysId);

    Optional<MajorIncidentSyncMapping> findByIncidentNumber(String incidentNumber);

    List<MajorIncidentSyncMapping> findBySnSysIdIn(List<String> snSysIds);
}
