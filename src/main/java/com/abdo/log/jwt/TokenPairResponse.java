package com.abdo.log.jwt;

public record TokenPairResponse(String accessToken, String refreshToken, String tokenType) {}
