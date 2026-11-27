package com.retailmanagement.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/** Forces the (deferred) CSRF token to be generated so the XSRF-TOKEN cookie is issued on every response. */
public class CsrfCookieFilter extends OncePerRequestFilter {
    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain) throws ServletException, IOException {
        CsrfToken t = (CsrfToken) req.getAttribute(CsrfToken.class.getName());
        if (t != null) t.getToken();
        chain.doFilter(req, res);
    }
}
