package com.datasten.cornelln.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class JwtResponse {
    private String accessToken;
    private String tokenType = "Bearer";
    private UserResponseDto user;

    public JwtResponse(String accessToken, UserResponseDto user) {
        this.accessToken = accessToken;
        this.user = user;
    }
}
