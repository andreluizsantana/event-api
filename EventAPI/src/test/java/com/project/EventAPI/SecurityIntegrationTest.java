package com.project.EventAPI;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.project.EventAPI.security.TokenService;
import com.project.EventAPI.support.AbstractIntegrationTest;
import java.time.Instant;
import java.util.List;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class SecurityIntegrationTest extends AbstractIntegrationTest {
  private static final String AUTH = "/api/auth/";
  private static final String EVENTS = "/api/events";
  private static final String EVENT = """
      {"titulo":"Festa","descricaoEvento":"Teste","status":"PENDENTE",
       "previsaoInicio":"2027-01-01T10:00:00","previsaoFim":"2027-01-01T11:00:00"}
      """;
  private final String password = UUID.randomUUID().toString();
  @Autowired JdbcClient db;
  @Autowired JsonMapper json;
  @Autowired JwtEncoder encoder;
  @Autowired JwtDecoder decoder;
  MockMvc mvc;

  @BeforeEach
  void setup(@Autowired WebApplicationContext context) {
    mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
  }

  private JsonNode send(String endpoint, Object body, int expected) throws Exception {
    var response = mvc.perform(post(AUTH + endpoint).contentType("application/json")
        .content(json.writeValueAsBytes(body))).andExpect(status().is(expected)).andReturn().getResponse();
    return json.readTree(response.getContentAsByteArray());
  }

  private String register() throws Exception {
    String email = UUID.randomUUID() + "@example.org";
    send("register", Map.of("nome", "Teste", "email", email, "password", password, "role", "ADMIN"), 202);
    return email;
  }

  private JsonNode login(String email) throws Exception {
    return send("login", Map.of("email", email, "password", password), 200);
  }

  private String bearer(JsonNode login) {
    return "Bearer " + login.get("accessToken").asString();
  }

  @Test
  void protectsSessionsAndCredentials() throws Exception {
    mvc.perform(get(EVENTS)).andExpect(status().isUnauthorized());
    mvc.perform(get(EVENTS).header("Authorization", "Bearer invalid")).andExpect(status().isUnauthorized());
    String email = register();
    send("register", Map.of("nome", "Outro", "email", email, "password", "different-secret"), 202);
    send("login", Map.of("email", email, "password", "wrong"), 401);
    var session = login(email);
    String access = bearer(session);
    mvc.perform(get(AUTH + "me").header("Authorization", access)).andExpect(status().isOk())
        .andExpect(jsonPath("$.role").value("USER")).andExpect(jsonPath("$.passwordHash").doesNotExist());
    mvc.perform(get("/api/users").header("Authorization", access)).andExpect(status().isForbidden());
    var jwt = decoder.decode(session.get("accessToken").asString());
    var header = JwsHeader.with(MacAlgorithm.HS256).build();
    var expired = JwtClaimsSet.builder().claims(map -> map.putAll(jwt.getClaims()))
        .issuedAt(Instant.now().minusSeconds(1800)).expiresAt(Instant.now().minusSeconds(1)).build();
    String invalid = encoder.encode(JwtEncoderParameters.from(header, expired)).getTokenValue();
    mvc.perform(get(EVENTS).header("Authorization", "Bearer " + invalid)).andExpect(status().isUnauthorized());
    var refresh = Map.of("refreshToken", session.get("refreshToken").asString());
    var next = send("refresh", refresh, 200);
    send("refresh", refresh, 401);
    mvc.perform(get(EVENTS).header("Authorization", access)).andExpect(status().isUnauthorized());
    mvc.perform(post(AUTH + "logout").header("Authorization", bearer(next))).andExpect(status().isNoContent());
    mvc.perform(get(EVENTS).header("Authorization", bearer(next))).andExpect(status().isUnauthorized());
    send("refresh", Map.of("refreshToken", next.get("refreshToken").asString()), 401);
  }

  @Test
  void isolatesAllEventResourcesAndAuditsTheActor() throws Exception {
    String email = register();
    String owner = bearer(login(email));
    String other = bearer(login(register()));
    long id = db.sql("SELECT id FROM usuarios WHERE email=?").param(email).query(Long.class).single();
    var response = mvc.perform(post(EVENTS).header("Authorization", owner).contentType("application/json")
        .content(EVENT)).andExpect(status().isCreated()).andReturn().getResponse();
    String url = EVENTS + "/" + json.readTree(response.getContentAsByteArray()).get("id").asLong();
    mvc.perform(post(EVENTS + "/lote").header("Authorization", owner).contentType("application/json")
        .content("[" + EVENT + "]")).andExpect(status().isCreated());
    mvc.perform(get(EVENTS).header("Authorization", other)).andExpect(jsonPath("$.content").isEmpty());
    mvc.perform(get(EVENTS).header("Authorization", owner)).andExpect(jsonPath("$.content.length()").value(2));
    for (String path : List.of("", "/historico", "/convidados", "/itens", "/fornecedores")) {
      mvc.perform(get(url + path).header("Authorization", other)).andExpect(status().isNotFound());
    }
    mvc.perform(put(url).contentType("application/json").content(EVENT).header("Authorization", other))
        .andExpect(status().isNotFound());
    mvc.perform(delete(url).header("Authorization", other)).andExpect(status().isNotFound());
    for (String path : List.of("/convidados", "/itens", "/fornecedores")) {
      var item = mvc.perform(post(url + path).header("Authorization", owner).contentType("application/json")
          .content("{\"nome\":\"Ana\",\"descricao\":\"Som\"}")).andExpect(status().isCreated()).andReturn();
      String child = url + path + "/" + json.readTree(item.getResponse().getContentAsByteArray()).get("id").asLong();
      mvc.perform(put(child).contentType("application/json").content("{}").header("Authorization", other))
          .andExpect(status().isNotFound());
      mvc.perform(delete(child).header("Authorization", other)).andExpect(status().isNotFound());
      mvc.perform(delete(child).header("Authorization", owner)).andExpect(status().isNoContent());
    }
    mvc.perform(delete(url).header("Authorization", owner)).andExpect(status().isNoContent());
    mvc.perform(get(url + "/historico").header("Authorization", owner)).andExpect(status().isOk())
        .andExpect(jsonPath("$.content[0].usuario").value(String.valueOf(id)));
    mvc.perform(get(url + "/historico").header("Authorization", other)).andExpect(status().isNotFound());
  }

  @Test
  void passwordChangeAndRecoveryRevokeSessions() throws Exception {
    String email = register();
    String access = bearer(login(email));
    mvc.perform(patch(AUTH + "password").header("Authorization", access).contentType("application/json")
        .content(json.writeValueAsBytes(Map.of("currentPassword", password, "password", UUID.randomUUID()))))
        .andExpect(status().isNoContent());
    mvc.perform(get(EVENTS).header("Authorization", access)).andExpect(status().isUnauthorized());
    send("login", Map.of("email", email, "password", password), 401);
    String code = UUID.randomUUID().toString();
    db.sql("INSERT INTO recuperacoes SELECT id,?,now()+interval '10 minutes' FROM usuarios WHERE email=?")
        .params(TokenService.digest(code), email).update();
    var reset = Map.of("token", code, "password", password);
    send("reset", reset, 204);
    send("reset", reset, 401);
    login(email);
  }

  @Test
  void adminRequiresSingleUseCodeAndCanRevokeAccess() throws Exception {
    String admin = register();
    String code = UUID.randomUUID().toString();
    db.sql("UPDATE usuarios SET role='ADMIN' WHERE email=?").param(admin).update();
    db.sql("INSERT INTO codigos_admin SELECT id,?,now()+interval '1 day' FROM usuarios WHERE email=?")
        .params(TokenService.digest(code), admin).update();
    send("login", Map.of("email", admin, "password", password), 401);
    var credentials = Map.of("email", admin, "password", password, "adminCode", code);
    String access = bearer(send("login", credentials, 200));
    send("login", credentials, 401);
    String email = register();
    String user = bearer(login(email));
    mvc.perform(post(EVENTS).header("Authorization", user).contentType("application/json").content(EVENT))
        .andExpect(status().isCreated());
    mvc.perform(get(EVENTS).header("Authorization", access)).andExpect(status().isOk())
        .andExpect(jsonPath("$.content").isNotEmpty());
    mvc.perform(get("/api/users").header("Authorization", access)).andExpect(status().isOk())
        .andExpect(jsonPath("$.content[*].passwordHash").doesNotExist());
    long id = db.sql("SELECT id FROM usuarios WHERE email=?").param(email).query(Long.class).single();
    mvc.perform(patch("/api/users/" + id).header("Authorization", access).contentType("application/json")
        .content("{\"ativo\":false}")).andExpect(status().isNoContent());
    mvc.perform(get(EVENTS).header("Authorization", user)).andExpect(status().isUnauthorized());
    send("login", Map.of("email", email, "password", password), 401);
  }

  @Test
  void rateLimitReturns429() throws Exception {
    String email = UUID.randomUUID() + "@example.org";
    db.sql("INSERT INTO tentativas VALUES (?,10,now()+interval '1 minute')")
        .param(TokenService.digest("login:" + email)).update();
    send("login", Map.of("email", email, "password", password), 429);
  }

  @Test
  void documentsBearerInSwagger() throws Exception {
    mvc.perform(get("/v3/api-docs")).andExpect(status().isOk())
        .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"));
  }
}
