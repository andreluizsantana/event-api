package com.project.EventAPI.security;

import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

public final class CurrentUser {
  private CurrentUser() {}

  private static Authentication authentication() {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    if (auth == null || !auth.isAuthenticated() || !auth.getName().matches("[1-9][0-9]*")) {
      throw new AuthenticationCredentialsNotFoundException("Autenticação obrigatória");
    }
    return auth;
  }

  public static long id() {
    return Long.parseLong(authentication().getName());
  }

  public static boolean admin() {
    return authentication().getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
  }
}
