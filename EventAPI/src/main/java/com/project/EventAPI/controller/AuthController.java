package com.project.EventAPI.controller;

import com.project.EventAPI.security.AttemptLimiter;
import com.project.EventAPI.security.TokenService;
import com.project.EventAPI.security.TokenService.Tokens;
import com.project.EventAPI.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {
  private final AuthService auth;
  private final TokenService tokens;
  private final AttemptLimiter limiter;

  public record Registration(@NotBlank @Size(max = 150) String nome, @NotBlank @Email @Size(max = 200) String email,
      @NotBlank @Size(min = 12, max = 72) String password) {}
  public record Login(@NotBlank @Email @Size(max = 200) String email, @NotBlank @Size(max = 72) String password,
      @Size(max = 128) String adminCode) {}
  public record Refresh(@NotBlank @Size(max = 128) String refreshToken) {}
  public record Reset(@NotBlank @Size(max = 128) String token, @NotBlank @Size(min = 12, max = 72) String password) {}
  public record Change(@NotBlank @Size(max = 72) String currentPassword,
      @NotBlank @Size(min = 12, max = 72) String password) {}

  @io.swagger.v3.oas.annotations.security.SecurityRequirements
  @PostMapping("/register")
  @ResponseStatus(HttpStatus.ACCEPTED)
  public void register(@Valid @RequestBody Registration dto, HttpServletRequest request) {
    limiter.check("register:" + request.getRemoteAddr(), 10);
    auth.register(dto.nome(), dto.email().toLowerCase(Locale.ROOT), dto.password());
  }

  @io.swagger.v3.oas.annotations.security.SecurityRequirements
  @PostMapping("/login")
  public Tokens login(@Valid @RequestBody Login dto, HttpServletRequest request) {
    String email = dto.email().toLowerCase(Locale.ROOT);
    limiter.check("ip:" + request.getRemoteAddr(), 60);
    limiter.check("login:" + email, 10);
    return auth.login(email, dto.password(), dto.adminCode());
  }

  @io.swagger.v3.oas.annotations.security.SecurityRequirements
  @PostMapping("/refresh")
  public Tokens refresh(@Valid @RequestBody Refresh dto, HttpServletRequest request) {
    limiter.check("refresh:" + request.getRemoteAddr(), 120);
    return auth.refresh(dto.refreshToken());
  }

  @PostMapping("/logout")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void logout(@AuthenticationPrincipal Jwt jwt) {
    tokens.logout(jwt.getId());
  }

  @PatchMapping("/password")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void changePassword(@Valid @RequestBody Change dto, @AuthenticationPrincipal Jwt jwt) {
    limiter.check("password:" + jwt.getSubject(), 10);
    auth.changePassword(dto.currentPassword(), dto.password());
  }

  @io.swagger.v3.oas.annotations.security.SecurityRequirements
  @PostMapping("/reset")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void reset(@Valid @RequestBody Reset dto, HttpServletRequest request) {
    limiter.check("reset:" + request.getRemoteAddr(), 10);
    auth.reset(dto.token(), dto.password());
  }
}
