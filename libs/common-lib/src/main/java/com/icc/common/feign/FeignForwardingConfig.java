package com.icc.common.feign;

import com.icc.common.correlation.CorrelationIds;
import com.icc.common.security.InternalServiceAuth;
import feign.RequestInterceptor;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Makes every Feign call carry the caller's token and the correlation id (D7, ARCHITECTURE).
 * When invoked outside an authenticated HTTP request (e.g. scheduled ServiceNow sync / webhook),
 * attaches the internal service key header for /internal/** endpoints.
 */
@Configuration
@ConditionalOnClass(name = "feign.RequestInterceptor")
@Import(FeignExceptionHandler.class)
public class FeignForwardingConfig {

    @Bean
    public RequestInterceptor callerContextInterceptor(@Value("${JWT_SECRET:}") String jwtSecret) {
        return forwardCallerContext(jwtSecret);
    }

    public RequestInterceptor forwardCallerContext() {
        return forwardCallerContext("");
    }

    public RequestInterceptor forwardCallerContext(String jwtSecret) {
        String internalKey = InternalServiceAuth.deriveKey(jwtSecret);
        return template -> {
            if (!template.headers().containsKey(HttpHeaders.AUTHORIZATION)) {
                RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
                if (attributes instanceof ServletRequestAttributes servletAttributes) {
                    String authorization = servletAttributes.getRequest().getHeader(HttpHeaders.AUTHORIZATION);
                    if (authorization != null) {
                        template.header(HttpHeaders.AUTHORIZATION, authorization);
                    }
                }
            }
            if (!template.headers().containsKey(HttpHeaders.AUTHORIZATION)
                    && !internalKey.isBlank()
                    && template.url().contains("/internal/")) {
                template.header(InternalServiceAuth.HEADER, internalKey);
            }
            if (!template.headers().containsKey(CorrelationIds.HEADER)) {
                String correlationId = MDC.get(CorrelationIds.MDC_KEY);
                if (correlationId != null) {
                    template.header(CorrelationIds.HEADER, correlationId);
                }
            }
        };
    }
}
