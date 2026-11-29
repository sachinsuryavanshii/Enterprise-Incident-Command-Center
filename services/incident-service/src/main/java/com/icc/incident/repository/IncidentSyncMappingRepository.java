package com.icc.incident.repository;

import com.icc.incident.entity.IncidentSyncMapping;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface IncidentSyncMappingRepository extends JpaRepository<IncidentSyncMapping, Long> {

    Optional<IncidentSyncMapping> findBySnSysId(String snSysId);

    Optional<IncidentSyncMapping> findByIncidentNumber(String incidentNumber);

    List<IncidentSyncMapping> findBySnSysIdIn(List<String> snSysIds);

    List<IncidentSyncMapping> findBySyncStatusAndSyncRetryCountLessThan(String syncStatus, int maxRetries);
}
