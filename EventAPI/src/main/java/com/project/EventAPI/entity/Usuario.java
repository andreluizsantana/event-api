package com.project.EventAPI.entity;

import jakarta.persistence.*;
import lombok.Getter;
import java.time.Instant;

@Getter
@Entity
@Table(name = "usuarios")
public class Usuario {
  public enum Role { USER, ADMIN }

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;
  private String nome;
  private String email;
  private String passwordHash;
  @Enumerated(EnumType.STRING)
  private Role role = Role.USER;
  private boolean ativo = true;
  @Version
  private Long version;

  @Column(insertable = false)
  private Instant updatedAt;

  protected Usuario() {}

  public void changePassword(String hash) {
    passwordHash = hash;
  }

  public void setActive(boolean active) {
    ativo = active;
  }

  @PreUpdate
  void updateTime() {
    updatedAt = Instant.now();
  }
}
