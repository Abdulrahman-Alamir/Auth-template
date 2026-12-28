package com.abdo.log.jwt;

import com.abdo.log.Appuser.AppUser;
import com.abdo.log.Appuser.AppUserService;
import com.abdo.log.tokens.RefreshTokenService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final AppUserService appUserService;

    public AuthController(
            AuthenticationManager authenticationManager,
            JwtService jwtService,
            RefreshTokenService refreshTokenService,
            AppUserService appUserService
    ) {
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
        this.appUserService = appUserService;
    }

    public record RegisterRequest(
            @NotBlank @Size(max = 255) String name,
            @NotBlank @Size(max = 255) String username,
            @NotBlank @Email @Size(max = 255) String email,
            @NotBlank String password
    ) {}

    @PostMapping("/register")
    public ResponseEntity<TokenPairResponse> register(@Valid @RequestBody RegisterRequest request) {
        AppUser user = appUserService.register(
                new AppUserService.RegisterCommand(
                        request.name(),
                        request.username(),
                        request.email(),
                        request.password()
                )
        );
        String accessToken = jwtService.generateAccessToken(user);
        RefreshTokenService.IssuedRefreshToken refreshToken = refreshTokenService.issue(user);

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new TokenPairResponse(accessToken, refreshToken.rawToken(), "Bearer"));
    }

    @PostMapping("/login")
    public ResponseEntity<TokenPairResponse> login(@Valid @RequestBody LoginRequest request) {
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(request.email(), request.password())
        );

        AppUser user = (AppUser) authentication.getPrincipal();
        String accessToken = jwtService.generateAccessToken(user);
        RefreshTokenService.IssuedRefreshToken refreshToken = refreshTokenService.issue(user);

        return ResponseEntity.ok(
                new TokenPairResponse(accessToken, refreshToken.rawToken(), "Bearer")
        );
    }

    @PostMapping("/refresh")
    public ResponseEntity<TokenPairResponse> refresh(@Valid @RequestBody RefreshRequest request) {
        RefreshTokenService.IssuedRefreshToken rotated = refreshTokenService.rotate(request.refreshToken());
        AppUser user = rotated.entity().getUser();
        String accessToken = jwtService.generateAccessToken(user);

        return ResponseEntity.ok(
                new TokenPairResponse(accessToken, rotated.rawToken(), "Bearer")
        );
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@Valid @RequestBody RefreshRequest request) {
        refreshTokenService.revoke(request.refreshToken());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/logout-all")
    public ResponseEntity<Void> logoutAll(@AuthenticationPrincipal AppUser user) {
        if (user != null) {
            refreshTokenService.revokeAll(user);
        }
        return ResponseEntity.noContent().build();
    }
}
