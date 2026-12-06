package com.realnike.config;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;

import java.io.IOException;
import java.util.Set;

public class CustomSuccessHandler implements AuthenticationSuccessHandler {

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request,
                                        HttpServletResponse response,
                                        Authentication authentication)
            throws IOException, ServletException {

        Set<String> roles = AuthorityUtils.authorityListToSet(authentication.getAuthorities());

        if (roles.contains("ROLE_ADMIN")) {
            response.sendRedirect("/admin");
        } else {
            var cache = new org.springframework.security.web.savedrequest.HttpSessionRequestCache();
            var saved = cache.getRequest(request, response);
            cache.removeRequest(request, response);
            boolean checkout = saved != null && "/checkout".equals(java.net.URI.create(saved.getRedirectUrl()).getPath());
            response.sendRedirect(request.getContextPath() + (checkout ? "/cart?checkout=1" : "/?login=1"));
        }
    }
}