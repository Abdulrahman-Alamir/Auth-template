package com.abdo.log.config;

import com.abdo.log.Appuser.AppRepository;
import com.abdo.log.Appuser.AppUser;
import com.abdo.log.tokens.OAuthExchangeCodeService;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;
import java.util.Map;

@Component
public class OAuth2SuccessHandler implements AuthenticationSuccessHandler {

    private final OAuthExchangeCodeService exchangeCodeService;
    private final AppRepository appRepository;
    private final String redirectUri;

    public OAuth2SuccessHandler(
            OAuthExchangeCodeService exchangeCodeService,
            AppRepository appRepository,
            @Value("${app.oauth2.redirect-uri:http://localhost:3000/oauth2/callback}") String redirectUri
    ) {
        this.exchangeCodeService = exchangeCodeService;
        this.appRepository = appRepository;
        this.redirectUri = redirectUri;
    }

    @Override
    public void onAuthenticationSuccess(
            HttpServletRequest request,
            HttpServletResponse response,
            Authentication authentication
    ) throws IOException, ServletException {
        String email = extractEmail(authentication);
        if (email == null || email.isBlank()) {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST, "OAuth2 provider did not return an email");
            return;
        }

        AppUser user = appRepository.findByEmail(email)
                .orElseThrow(() -> new IllegalStateException("OAuth2 user not found for email: " + email));

        String code = exchangeCodeService.issue(user);

        String targetUrl = UriComponentsBuilder.fromUriString(redirectUri)
                .queryParam("code", code)
                .build()
                .encode()
                .toUriString();

        response.sendRedirect(targetUrl);
    }

    private String extractEmail(Authentication authentication) {
        Object principal = authentication.getPrincipal();
        if (principal instanceof AppUser appUser) {
            return appUser.getEmail();
        }
        if (principal instanceof OAuth2User oauth2User) {
            Map<String, Object> attrs = oauth2User.getAttributes();
            Object email = attrs.get("email");
            return email != null ? email.toString() : null;
        }
        return authentication.getName();
    }
}