package com.project.EventAPI;

import static org.assertj.core.api.Assertions.assertThat;
import java.sql.DriverManager;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.postgresql.PostgreSQLContainer;

class OwnershipMigrationTest {
  @Test
  void quarantinesLegacyDataWithoutLosingHistory() throws Exception {
    try (var db = new PostgreSQLContainer("postgres:16-alpine")) {
      db.start();
      String url = db.getJdbcUrl();
      Flyway.configure().dataSource(url, db.getUsername(), db.getPassword()).target("3").load().migrate();
      try (var connection = DriverManager.getConnection(url, db.getUsername(), db.getPassword());
           var sql = connection.createStatement()) {
        sql.execute("""
            INSERT INTO eventos(id, criado_em, descricao_evento, previsao_inicio, previsao_fim, status, titulo)
            VALUES (1,now(),'Teste',now(),now(),'PENDENTE','Legado');
            INSERT INTO revinfo(id,timestamp) VALUES (1,0);
            INSERT INTO eventos_aud(id,rev,titulo) VALUES (1,1,'Original');
            """);
        Flyway.configure().dataSource(url, db.getUsername(), db.getPassword()).load().migrate();
        try (var rows = sql.executeQuery("""
            SELECT e.titulo, a.titulo FROM eventos e JOIN eventos_aud a USING(id,usuario_id)
            JOIN usuarios u ON u.id = e.usuario_id WHERE NOT u.ativo AND u.id=0
            """)) {
          assertThat(rows.next()).isTrue();
          assertThat(rows.getString(1)).isEqualTo("Legado");
          assertThat(rows.getString(2)).isEqualTo("Original");
        }
      }
    }
  }
}
