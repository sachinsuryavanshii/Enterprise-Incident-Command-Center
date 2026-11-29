package com.icc.assignment.controller;

import com.icc.assignment.dto.InternalDirectoryResponse;
import com.icc.assignment.service.UserService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Service-to-service ServiceNow identity directory lookup. */
@RestController
@RequestMapping("/internal/assignment")
public class InternalAssignmentController {

    private final UserService userService;

    public InternalAssignmentController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/directory")
    public InternalDirectoryResponse directory() {
        return userService.directory();
    }
}
