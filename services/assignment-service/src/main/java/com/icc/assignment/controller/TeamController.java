package com.icc.assignment.controller;

import com.icc.assignment.dto.TeamResponse;
import com.icc.assignment.service.TeamService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping({"/api/teams", "/api/groups"})
public class TeamController {

    private final TeamService teamService;

    public TeamController(TeamService teamService) {
        this.teamService = teamService;
    }

    @GetMapping
    public List<TeamResponse> list(@RequestParam(defaultValue = "false") boolean refresh) {
        return teamService.listTeams(refresh);
    }
}
