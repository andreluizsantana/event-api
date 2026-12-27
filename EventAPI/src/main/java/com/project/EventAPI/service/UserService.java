package com.project.EventAPI.service;

import com.project.EventAPI.entity.Usuario;
import com.project.EventAPI.exception.ResourceNotFoundException;
import com.project.EventAPI.repository.UserRepository;
import com.project.EventAPI.security.CurrentUser;
import com.project.EventAPI.security.TokenService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserService {
  private final UserRepository users;
  private final TokenService tokens;

  public record Profile(long id, String nome, String email, Usuario.Role role, boolean ativo) {
    static Profile from(Usuario user) {
      return new Profile(user.getId(), user.getNome(), user.getEmail(), user.getRole(), user.isAtivo());
    }
  }

  public Profile me() {
    return Profile.from(users.findById(CurrentUser.id()).orElseThrow(TokenService::invalid));
  }

  @PreAuthorize("hasRole('ADMIN')")
  public Page<Profile> list(Pageable page) {
    for (var order : page.getSort()) {
      if (!java.util.Set.of("id", "nome", "email", "role", "ativo").contains(order.getProperty())) {
        throw new IllegalArgumentException("Ordenação inválida");
      }
    }
    return users.findByIdGreaterThan(0L, page).map(Profile::from);
  }

  @Transactional
  @PreAuthorize("hasRole('ADMIN')")
  public void setActive(long id, boolean active) {
    Usuario user = users.findLockedByIdAndRole(id, Usuario.Role.USER).filter(u -> u.getId() > 0)
        .orElseThrow(() -> new ResourceNotFoundException("Usuário não encontrado"));
    user.setActive(active);
    if (!active) tokens.revoke(id);
  }
}
