package com.project.EventAPI.repository;

import com.project.EventAPI.entity.Usuario;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

public interface UserRepository extends JpaRepository<Usuario, Long> {
  Page<Usuario> findByIdGreaterThan(Long id, Pageable page);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  Optional<Usuario> findLockedByIdAndRole(Long id, Usuario.Role role);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  Optional<Usuario> findByEmailAndAtivoTrue(String email);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  Optional<Usuario> findLockedByIdAndAtivoTrue(Long id);
}
