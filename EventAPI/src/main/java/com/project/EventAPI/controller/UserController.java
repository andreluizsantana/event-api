package com.project.EventAPI.controller;

import com.project.EventAPI.service.UserService;
import com.project.EventAPI.service.UserService.Profile;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PagedModel;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
public class UserController {
  private final UserService users;

  public record Status(@NotNull Boolean ativo) {}

  @GetMapping("/api/auth/me")
  public Profile me() {
    return users.me();
  }

  @GetMapping("/api/users")
  public PagedModel<Profile> list(Pageable page) {
    return new PagedModel<>(users.list(page));
  }

  @PatchMapping("/api/users/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void setActive(@PathVariable long id, @Valid @RequestBody Status status) {
    users.setActive(id, status.ativo());
  }
}
