package com.icc.assignment.controller;

import com.icc.assignment.dto.AdminUserResponse;
import com.icc.assignment.dto.DirectoryComplianceResponse;
import com.icc.assignment.dto.RoleResponse;
import com.icc.assignment.dto.TeamResponse;
import com.icc.assignment.service.DirectoryComplianceService;
import com.icc.assignment.service.TeamService;
import com.icc.assignment.service.UserService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasAuthority('GROUP_Administration_ICC')")
public class AdminDirectoryController {

    private final UserService userService;
    private final TeamService teamService;
    private final DirectoryComplianceService complianceService;

    public AdminDirectoryController(UserService userService,
                                    TeamService teamService,
                                    DirectoryComplianceService complianceService) {
        this.userService = userService;
        this.teamService = teamService;
        this.complianceService = complianceService;
    }

    @GetMapping("/users")
    public List<AdminUserResponse> users(@RequestParam(defaultValue = "false") boolean refresh) {
        return userService.listAdminUsers(refresh);
    }

    @GetMapping("/groups")
    public List<TeamResponse> groups(@RequestParam(defaultValue = "false") boolean refresh) {
        return teamService.listTeams(refresh);
    }

    @GetMapping("/roles")
    public List<RoleResponse> roles(@RequestParam(defaultValue = "false") boolean refresh) {
        return userService.listRoles(refresh);
    }

    @GetMapping("/compliance")
    public DirectoryComplianceResponse compliance(@RequestParam(defaultValue = "true") boolean refresh) {
        return complianceService.evaluate(refresh);
    }
}
