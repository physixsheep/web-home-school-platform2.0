package com.homeschool.platform.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.homeschool.platform.common.api.ApiErrorCodes;
import com.homeschool.platform.common.api.ApiResponse;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final UserDetailsServiceImpl userDetailsService;
    private final ObjectMapper objectMapper;

    public JwtAuthenticationFilter(
            JwtService jwtService,
            UserDetailsServiceImpl userDetailsService,
            ObjectMapper objectMapper) {
        this.jwtService = jwtService;
        this.userDetailsService = userDetailsService;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {
        String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = authorization.substring(7).trim();
        try {
            Claims claims = jwtService.parseClaims(token);
            Object userIdClaim = claims.get("uid");
            Object versionClaim = claims.get("ver");
            if (!(userIdClaim instanceof Number)
                    || !(versionClaim instanceof Number)
                    || SecurityContextHolder.getContext().getAuthentication() != null) {
                filterChain.doFilter(request, response);
                return;
            }

            UserPrincipal principal =
                    (UserPrincipal) userDetailsService.loadUserByUsername(claims.getSubject());
            long tokenUserId = ((Number) userIdClaim).longValue();
            int tokenVersion = ((Number) versionClaim).intValue();
            if (principal.isEnabled()
                    && principal.isAccountNonLocked()
                    && Objects.equals(principal.getUserId(), tokenUserId)
                    && principal.getTokenVersion() == tokenVersion) {
                UsernamePasswordAuthenticationToken authentication =
                        new UsernamePasswordAuthenticationToken(
                                principal,
                                null,
                                principal.getAuthorities());
                authentication.setDetails(
                        new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContextHolder.getContext().setAuthentication(authentication);
                if (principal.isMustChangePassword()
                        && !isInitialPasswordExempt(request.getRequestURI())) {
                    response.setStatus(HttpServletResponse.SC_FORBIDDEN);
                    response.setCharacterEncoding(StandardCharsets.UTF_8.name());
                    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                    objectMapper.writeValue(
                            response.getWriter(),
                            ApiResponse.failure(
                                    ApiErrorCodes.FORBIDDEN,
                                    "首次登录必须先修改初始密码"));
                    return;
                }
            }
        } catch (JwtException | IllegalArgumentException ignored) {
            SecurityContextHolder.clearContext();
        }

        filterChain.doFilter(request, response);
    }

    private boolean isInitialPasswordExempt(String uri) {
        return "/api/v1/auth/me".equals(uri)
                || "/api/v1/auth/password".equals(uri)
                || "/api/v1/auth/logout".equals(uri)
                || "/api/v1/auth/refresh".equals(uri);
    }
}

