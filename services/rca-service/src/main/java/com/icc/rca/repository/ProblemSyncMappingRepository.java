package com.icc.rca.repository;

import com.icc.rca.entity.ProblemSyncMapping;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ProblemSyncMappingRepository extends JpaRepository<ProblemSyncMapping, Long> {

    Optional<ProblemSyncMapping> findBySnSysId(String snSysId);

    Optional<ProblemSyncMapping> findByProblemNumber(String problemNumber);

    List<ProblemSyncMapping> findBySnSysIdIn(List<String> snSysIds);
}
