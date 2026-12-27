package com.project.EventAPI.security;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;

@Component
@EnableScheduling
@RequiredArgsConstructor
public class AttemptLimiter {
  private final JdbcClient db;

  public void check(String key, int limit) {
    int count = db.sql("""
        INSERT INTO tentativas AS t VALUES (?, 1, now() + interval '10 minutes')
        ON CONFLICT (chave) DO UPDATE SET
          total = CASE WHEN t.expira_em <= now() THEN 1 ELSE t.total + 1 END,
          expira_em = CASE WHEN t.expira_em <= now() THEN excluded.expira_em ELSE t.expira_em END
        RETURNING total
        """).param(TokenService.digest(key)).query(Integer.class).single();
    if (count > limit) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
  }

  @Scheduled(fixedDelay = 3600000)
  void cleanup() {
    db.sql("DELETE FROM tentativas WHERE expira_em <= now()").update();
    db.sql("DELETE FROM sessoes WHERE expires_at <= now()").update();
    db.sql("DELETE FROM recuperacoes WHERE expires_at <= now()").update();
    db.sql("DELETE FROM codigos_admin WHERE expires_at <= now()").update();
  }
}
