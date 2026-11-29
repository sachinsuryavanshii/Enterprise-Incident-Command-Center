package com.icc.rca.servicenow;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "servicenow")
public class ServiceNowProblemProperties {

    private boolean enabled = true;
    private boolean mockMode = false;
    private String instanceUrl = "https://dev483826.service-now.com";
    private String username = "admin";
    private String password = "";
    private int connectTimeoutMs = 5000;
    private int readTimeoutMs = 15000;
    private String problemWorkflowBaseUri = "/api/2316129/icc_problem";

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public boolean isMockMode() {
        return mockMode;
    }

    public void setMockMode(boolean mockMode) {
        this.mockMode = mockMode;
    }

    public String getInstanceUrl() {
        return instanceUrl;
    }

    public void setInstanceUrl(String instanceUrl) {
        this.instanceUrl = instanceUrl;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public int getConnectTimeoutMs() {
        return connectTimeoutMs;
    }

    public void setConnectTimeoutMs(int connectTimeoutMs) {
        this.connectTimeoutMs = connectTimeoutMs;
    }

    public int getReadTimeoutMs() {
        return readTimeoutMs;
    }

    public void setReadTimeoutMs(int readTimeoutMs) {
        this.readTimeoutMs = readTimeoutMs;
    }

    public String getProblemWorkflowBaseUri() {
        return problemWorkflowBaseUri;
    }

    public void setProblemWorkflowBaseUri(String problemWorkflowBaseUri) {
        this.problemWorkflowBaseUri = problemWorkflowBaseUri;
    }

    public String normalizedBaseUrl() {
        if (instanceUrl == null) {
            return "";
        }
        String trimmed = instanceUrl.trim();
        return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }
}
