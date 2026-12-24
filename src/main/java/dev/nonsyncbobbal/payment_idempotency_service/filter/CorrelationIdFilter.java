package dev.nonsyncbobbal.payment_idempotency_service.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import lombok.extern.slf4j.Slf4j;

import org.slf4j.MDC;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
@Slf4j
public class CorrelationIdFilter
        extends OncePerRequestFilter {

    public static final String HEADER_NAME =
            "X-Correlation-ID";

    public static final String MDC_KEY =
            "correlationId";

    private static final Pattern VALID_ID =
            Pattern.compile("[A-Za-z0-9_-]{1,64}");

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain)
            throws ServletException, IOException {

        String correlationId =
                request.getHeader(HEADER_NAME);

        if (correlationId == null ||
                !VALID_ID.matcher(correlationId).matches()) {

            correlationId = UUID.randomUUID().toString();
        }

        long startTime = System.nanoTime();

        MDC.put(MDC_KEY, correlationId);

        request.setAttribute(MDC_KEY, correlationId);

        response.setHeader(HEADER_NAME, correlationId);

        try {

            log.info(
                    "Request started: {} {}",
                    request.getMethod(),
                    request.getRequestURI()
            );

            filterChain.doFilter(request, response);

            log.info(
                    "Request completed: {} {} status={} duration={}ms",
                    request.getMethod(),
                    request.getRequestURI(),
                    response.getStatus(),
                    TimeUnit.NANOSECONDS.toMillis(
                            System.nanoTime() - startTime
                    )
            );

        } finally {

            MDC.remove(MDC_KEY);
        }
    }
}