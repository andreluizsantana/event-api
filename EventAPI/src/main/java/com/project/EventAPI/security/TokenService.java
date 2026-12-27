package com.project.EventAPI.security;

import com.project.EventAPI.entity.Usuario;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class TokenService {
  private final JdbcClient db;
  private final JwtEncoder encoder;
  private final SecureRandom random = new SecureRandom();

  public record Tokens(String accessToken, String refreshToken, int expiresIn) {}

  public static byte[] digest(String value) {
    try {
      return MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  public Tokens issue(Usuario user) {
    UUID id = UUID.randomUUID();
    byte[] bytes = new byte[32];
    random.nextBytes(bytes);
    String refresh = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    db.sql("INSERT INTO sessoes VALUES (?, ?, ?, now() + interval '7 days')")
        .params(id, user.getId(), digest(refresh)).update();
    Instant now = Instant.now();
    var claims = JwtClaimsSet.builder().issuer(SecurityConfig.ISSUER).audience(List.of(SecurityConfig.AUDIENCE))
        .subject(user.getId().toString()).id(id.toString()).issuedAt(now).expiresAt(now.plusSeconds(900))
        .claim("role", user.getRole().name()).build();
    var header = JwsHeader.with(MacAlgorithm.HS256).build();
    return new Tokens(encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue(), refresh, 900);
  }

  public long owner(String token, boolean reset) {
    String sql = reset
        ? "SELECT usuario_id FROM recuperacoes WHERE token_hash = ? AND expires_at > now()"
        : "SELECT usuario_id FROM sessoes WHERE refresh_hash = ? AND expires_at > now()";
    return db.sql(sql).param(digest(token)).query(Long.class).optional().orElseThrow(TokenService::invalid);
  }

  public void consume(String token, boolean reset) {
    String sql = reset
        ? "DELETE FROM recuperacoes WHERE token_hash = ? AND expires_at > now()"
        : "DELETE FROM sessoes WHERE refresh_hash = ? AND expires_at > now()";
    if (db.sql(sql).param(digest(token)).update() != 1) throw invalid();
  }

  public void logout(String session) {
    db.sql("DELETE FROM sessoes WHERE id = ?").param(UUID.fromString(session)).update();
  }

  public void revoke(long id) {
    db.sql("DELETE FROM sessoes WHERE usuario_id = ?").param(id).update();
    db.sql("DELETE FROM codigos_admin WHERE usuario_id = ?").param(id).update();
    db.sql("DELETE FROM recuperacoes WHERE usuario_id = ?").param(id).update();
  }

  public static BadCredentialsException invalid() {
    return new BadCredentialsException("Credenciais inválidas");
  }
}
