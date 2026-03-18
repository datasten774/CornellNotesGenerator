package com.datasten.cornelln.controller.auth;

import com.datasten.cornelln.dto.JwtResponse;
import com.datasten.cornelln.dto.LoginRequest;
import com.datasten.cornelln.dto.SignupRequest;
import com.datasten.cornelln.dto.UserResponseDto;
import com.datasten.cornelln.entity.User;
import com.datasten.cornelln.repository.UserRepository;
import com.datasten.cornelln.security.JwtTokenProvider;
import com.datasten.cornelln.service.UserAuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.client.authentication.OAuth2AuthenticationToken;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

import static org.springframework.http.HttpStatus.NOT_FOUND;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final UserRepository userRepository;
    private final UserAuthService userAuthService;
    private final AuthenticationManager authenticationManager;
    private final JwtTokenProvider jwtTokenProvider;

    // ── Sign up ──────────────────────────────────────────────────────────────

    @PostMapping("/signup")
    public ResponseEntity<JwtResponse> signup(@Valid @RequestBody SignupRequest request) {
        User user = userAuthService.signup(request);

        Authentication auth = authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(
                        request.getEmail(), request.getPassword()));
        SecurityContextHolder.getContext().setAuthentication(auth);

        String token = jwtTokenProvider.generateToken(auth);
        return ResponseEntity.status(HttpStatus.CREATED).body(new JwtResponse(token, toDto(user)));
    }

    // ── Log in ───────────────────────────────────────────────────────────────

    @PostMapping("/login")
    public ResponseEntity<JwtResponse> login(@Valid @RequestBody LoginRequest request) {
        Authentication auth;
        try {
            auth = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(
                            request.getEmail(), request.getPassword()));
        } catch (BadCredentialsException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }

        SecurityContextHolder.getContext().setAuthentication(auth);

        String token = jwtTokenProvider.generateToken(auth);
        User user = userRepository.findByEmail(auth.getName())
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "User not found"));

        return ResponseEntity.ok(new JwtResponse(token, toDto(user)));
    }

    // ── Current user ─────────────────────────────────────────────────────────

    @GetMapping("/me")
    public UserResponseDto me(Authentication authentication) {
        User user;

        if (authentication instanceof OAuth2AuthenticationToken oauthToken) {
            Map<String, Object> attrs = oauthToken.getPrincipal().getAttributes();
            String providerId = String.valueOf(
                    attrs.get("sub") != null ? attrs.get("sub") : attrs.get("id"));
            String provider = oauthToken.getAuthorizedClientRegistrationId();

            user = userRepository.findByProviderAndProviderId(provider, providerId)
                    .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "User not found"));
        } else {
            // JWT auth: authentication.getName() == email
            user = userRepository.findByEmail(authentication.getName())
                    .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "User not found"));
        }

        return toDto(user);
    }

    // ── Log out ──────────────────────────────────────────────────────────────

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest request,
                                       HttpServletResponse response,
                                       Authentication authentication) {
        new SecurityContextLogoutHandler().logout(request, response, authentication);
        return ResponseEntity.noContent().build();
    }

    // ── Helper ───────────────────────────────────────────────────────────────

    private UserResponseDto toDto(User user) {
        return UserResponseDto.builder()
                .id(user.getId())
                .username(user.getUsername())
                .email(user.getEmail())
                .provider(user.getProvider())
                .build();
    }
}
