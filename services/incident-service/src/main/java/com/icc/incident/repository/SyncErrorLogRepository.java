package com.icc.incident.repository;

import com.icc.incident.entity.SyncErrorLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SyncErrorLogRepository extends JpaRepository<SyncErrorLog, Long> {

    List<SyncErrorLog> findByResolvedFalseAndRetryCountLessThanOrderByIdAsc(int maxRetries);
}
