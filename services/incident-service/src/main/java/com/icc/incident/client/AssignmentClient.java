package com.icc.incident.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;

import java.time.Instant;
import java.util.List;

@FeignClient(name = "assignment-service")
public interface AssignmentClient {

    @GetMapping("/internal/assignment/directory")
    DirectoryResponse directory();

    @GetMapping("/api/teams")
    List<TeamDto> teams();

    record TeamDto(String id, String name, String description, String snGroupSysId,
                   List<String> roles, boolean supportGroup, boolean roleCompliant) {
    }

    record DirectoryResponse(List<DirectoryUserDto> users, List<DirectoryGroupDto> groups, Instant syncedAt) {
    }

    record DirectoryUserDto(String snUserSysId, String fullName, String email, String primaryGroupSysId,
                            String primaryGroupName, List<String> groups, List<String> groupSysIds, List<String> roles) {
    }

    record DirectoryGroupDto(String snGroupSysId, String name, List<String> roles, boolean supportGroup) {
    }
}
