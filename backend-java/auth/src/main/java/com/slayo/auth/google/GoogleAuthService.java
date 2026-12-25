package com.slayo.auth.google;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.Map;

@Service
public class GoogleAuthService {

    private static final String AUTH_ENDPOINT = "https://accounts.google.com/o/oauth2/v2/auth";
    private static final String TOKEN_ENDPOINT = "https://oauth2.googleapis.com/token";
    private static final String USERINFO_ENDPOINT = "https://www.googleapis.com/oauth2/v3/userinfo";

    private final RestClient http = RestClient.create();

    private final String clientId;
    private final String clientSecret;
    private final String redirectUri;
    private final String frontendUrl;

    public GoogleAuthService(
            @Value("${slayo.google.client-id}") String clientId,
            @Value("${slayo.google.client-secret}") String clientSecret,
            @Value("${slayo.google.redirect-uri}") String redirectUri,
            @Value("${slayo.frontend-url}") String frontendUrl) {
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.redirectUri = redirectUri;
        this.frontendUrl = frontendUrl;
    }

    public boolean configured() {
        return !clientId.isBlank() && !clientSecret.isBlank();
    }

    public String buildConsentRedirect(String state) {
        return UriComponentsBuilder.fromUriString(AUTH_ENDPOINT)
                .queryParam("client_id", clientId)
                .queryParam("redirect_uri", redirectUri)
                .queryParam("response_type", "code")
                .queryParam("scope", "openid email profile")
                .queryParam("state", state)
                .queryParam("prompt", "select_account")
                .build()
                .encode()
                .toUriString();
    }

    public String exchangeCode(String code) {
        MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
        form.add("code", code);
        form.add("client_id", clientId);
        form.add("client_secret", clientSecret);
        form.add("redirect_uri", redirectUri);
        form.add("grant_type", "authorization_code");

        Map<?, ?> body = http.post()
                .uri(TOKEN_ENDPOINT)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(form)
                .retrieve()
                .body(Map.class);

        if (body == null || body.get("access_token") == null) {
            throw new IllegalStateException("Google did not return an access_token");
        }
        return body.get("access_token").toString();
    }

    public Map<?, ?> fetchUserInfo(String accessToken) {
        Map<?, ?> body = http.get()
                .uri(USERINFO_ENDPOINT)
                .header("Authorization", "Bearer " + accessToken)
                .retrieve()
                .body(Map.class);

        if (body == null) {
            throw new IllegalStateException("Google did not return user info");
        }
        return body;
    }

    public String frontendRedirect(String token) {
        return frontendUrl + "/studio#token=" + token;
    }

    public String frontendError(String reason) {
        return frontendUrl + "/login?error=" + reason;
    }
}
