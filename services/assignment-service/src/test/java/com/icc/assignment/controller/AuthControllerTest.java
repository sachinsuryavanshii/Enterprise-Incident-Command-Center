package com.icc.assignment.controller;

import com.icc.assignment.dto.LoginRequest;
import com.icc.assignment.dto.LoginResponse;
import com.icc.assignment.dto.UserResponse;
import com.icc.assignment.exception.InvalidCredentialsException;
import com.icc.assignment.service.AuthService;
import com.icc.common.web.GlobalExceptionHandler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class AuthControllerTest {

    @Mock
    private AuthService authService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new AuthController(authService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void login_returnsTokenAndUser_withoutAnyPassword() throws Exception {
        UserResponse user = new UserResponse("23da864e83745f10f6f75529feaad3bd",
                "priya.nair@icc.com", "Priya Nair", "priya.nair@icc.com",
                "d625dccec0a8016700a222a0f7900d06", "Service Desk",
                List.of("Service Desk"), List.of("d625dccec0a8016700a222a0f7900d06"),
                List.of("itil"), "23da864e83745f10f6f75529feaad3bd",
                "d625dccec0a8016700a222a0f7900d06", true);
        when(authService.login(any(LoginRequest.class)))
                .thenReturn(new LoginResponse("the-token", "Bearer", 3600, user));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"priya.nair@icc.com\",\"password\":\"iccDemo@2026\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").value("the-token"))
                .andExpect(jsonPath("$.user.group").value("Service Desk"))
                .andExpect(jsonPath("$.user.roles[0]").value("itil"))
                .andExpect(content().string(not(containsString("password"))));
    }

    @Test
    void login_withBlankEmail_is400() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"\",\"password\":\"pw\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void login_withWrongCredentials_is401() throws Exception {
        when(authService.login(any(LoginRequest.class))).thenThrow(new InvalidCredentialsException());

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nobody@icc.com\",\"password\":\"wrong\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").value("Invalid email or password"));
    }
}
