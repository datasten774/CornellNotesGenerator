package com.datasten.cornelln.security;

import com.datasten.cornelln.entity.User;
import com.datasten.cornelln.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
@RequiredArgsConstructor
public class CustomOAuth2UserService extends DefaultOAuth2UserService {

    private final UserRepository userRepository;

    @Override
    public OAuth2User loadUser(OAuth2UserRequest userRequest) throws OAuth2AuthenticationException {
        OAuth2User oauth2User = super.loadUser(userRequest);

        String provider   = userRequest.getClientRegistration().getRegistrationId();
        Map<String, Object> attributes = oauth2User.getAttributes();

        // Google uses "sub", GitHub uses "id"
        String providerId = String.valueOf(
                attributes.get("sub") != null ? attributes.get("sub") : attributes.get("id")
        );

        String email = (String) attributes.get("email");
        if (email == null) {
            // GitHub private-email fallback
            String login = (String) attributes.getOrDefault("login", providerId);
            email = login + "@users.noreply.github.com";
        }

        String username = (String) attributes.getOrDefault("name",
                attributes.getOrDefault("login", email));

        final String resolvedEmail    = email;
        final String resolvedUsername = username;

        userRepository.findByProviderAndProviderId(provider, providerId)
                .ifPresentOrElse(
                        existing -> {
                            existing.setEmail(resolvedEmail);
                            existing.setUsername(resolvedUsername);
                            userRepository.save(existing);
                        },
                        () -> userRepository.save(User.builder()
                                .username(resolvedUsername)
                                .email(resolvedEmail)
                                .provider(provider)
                                .providerId(providerId)
                                .build())
                );

        return oauth2User;
    }
}
