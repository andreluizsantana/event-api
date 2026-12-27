package com.project.EventAPI.service;

import com.project.EventAPI.entity.Usuario;
import com.project.EventAPI.repository.UserRepository;
import com.project.EventAPI.security.CurrentUser;
import com.project.EventAPI.security.TokenService;
import com.project.EventAPI.security.TokenService.Tokens;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class AuthService {
  private final UserRepository users;
  private final PasswordEncoder passwords;
  private final TokenService tokens;
  private final JdbcClient db;
  private final String dummy;

  public AuthService(UserRepository users, PasswordEncoder passwords, TokenService tokens, JdbcClient db) {
    this.users = users;
    this.passwords = passwords;
    this.tokens = tokens;
    this.db = db;
    dummy = passwords.encode(UUID.randomUUID().toString());
  }

  private String encode(String password) {
    if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
      throw new IllegalArgumentException("Senha excede 72 bytes");
    }
    return passwords.encode(password);
  }

  public void register(String name, String email, String password) {
    db.sql("INSERT INTO usuarios(nome,email,password_hash) VALUES (?,?,?) ON CONFLICT(email) DO NOTHING")
        .params(name.strip(), email, encode(password)).update();
  }

  public Tokens login(String email, String password, String adminCode) {
    var user = users.findByEmailAndAtivoTrue(email);
    if (password.getBytes(StandardCharsets.UTF_8).length > 72
        || !passwords.matches(password, user.map(Usuario::getPasswordHash).orElse(dummy))) {
      throw TokenService.invalid();
    }
    Usuario account = user.orElseThrow(TokenService::invalid);
    if (account.getRole() == Usuario.Role.ADMIN) {
      if (adminCode == null || db.sql("""
          DELETE FROM codigos_admin WHERE usuario_id = ? AND codigo_hash = ? AND expires_at > now()
          """).params(account.getId(), TokenService.digest(adminCode)).update() != 1) {
        throw TokenService.invalid();
      }
    }
    return tokens.issue(account);
  }

  public Tokens refresh(String token) {
    Usuario user = active(tokens.owner(token, false));
    tokens.consume(token, false);
    return tokens.issue(user);
  }

  public void reset(String token, String password) {
    Usuario user = active(tokens.owner(token, true));
    tokens.consume(token, true);
    replacePassword(user, password);
  }

  public void changePassword(String current, String password) {
    Usuario user = active(CurrentUser.id());
    if (current.getBytes(StandardCharsets.UTF_8).length > 72 || !passwords.matches(current, user.getPasswordHash())) {
      throw TokenService.invalid();
    }
    replacePassword(user, password);
  }

  private void replacePassword(Usuario user, String password) {
    user.changePassword(encode(password));
    tokens.revoke(user.getId());
  }

  private Usuario active(long id) {
    return users.findLockedByIdAndAtivoTrue(id).orElseThrow(TokenService::invalid);
  }
}
