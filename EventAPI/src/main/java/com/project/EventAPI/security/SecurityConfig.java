package com.project.EventAPI.security;

import java.time.Duration;
import java.util.Base64;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {
  public static final String ISSUER = "https://event-api.invalid";
  public static final String AUDIENCE = "event-api-resources";

  @Bean
  PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder(12);
  }

  @Bean
  SecretKey signingKey(@Value("${JWT_SECRET}") String encoded) {
    byte[] key = Base64.getDecoder().decode(encoded);
    if (key.length != 32) throw new IllegalStateException("JWT_SECRET deve conter 32 bytes em Base64");
    return new SecretKeySpec(key, "HmacSHA256");
  }

  @Bean
  JwtEncoder encoder(SecretKey key) {
    return NimbusJwtEncoder.withSecretKey(key).algorithm(MacAlgorithm.HS256).build();
  }

  @Bean
  JwtDecoder decoder(SecretKey key, JdbcClient db) {
    var decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
    OAuth2TokenValidator<Jwt> session = jwt -> {
      boolean valid = jwt.getExpiresAt() != null && jwt.getAudience() != null
          && jwt.getAudience().contains(AUDIENCE) && jwt.getId() != null && jwt.getSubject() != null
          && jwt.getId().matches("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")
          && jwt.getClaimAsString("role") != null
          && db.sql("""
              SELECT EXISTS (SELECT FROM sessoes s JOIN usuarios u ON u.id = s.usuario_id
              WHERE s.id = cast(? as uuid) AND u.id::text = ? AND u.role = ? AND u.ativo AND s.expires_at > now())
              """).params(jwt.getId(), jwt.getSubject(), jwt.getClaimAsString("role")).query(Boolean.class).single();
      return valid ? OAuth2TokenValidatorResult.success()
          : OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
    };
    decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
        new JwtTimestampValidator(Duration.ZERO), new JwtIssuerValidator(ISSUER), session));
    return decoder;
  }

  @Bean
  SecurityFilterChain api(HttpSecurity http) throws Exception {
    var roles = new JwtGrantedAuthoritiesConverter();
    roles.setAuthoritiesClaimName("role");
    roles.setAuthorityPrefix("ROLE_");
    var converter = new JwtAuthenticationConverter();
    converter.setJwtGrantedAuthoritiesConverter(roles);
    return http.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        // A API aceita apenas Bearer explícito e JSON, sem credenciais automáticas do navegador.
        .csrf(csrf -> csrf.ignoringRequestMatchers("/api/**"))
        .authorizeHttpRequests(auth -> auth
            .requestMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/login",
                "/api/auth/refresh", "/api/auth/reset").permitAll()
            .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
            .requestMatchers("/api/users/**").hasRole("ADMIN")
            .anyRequest().authenticated())
        .oauth2ResourceServer(o -> o.jwt(j -> j.jwtAuthenticationConverter(converter)))
        .build();
  }
}
