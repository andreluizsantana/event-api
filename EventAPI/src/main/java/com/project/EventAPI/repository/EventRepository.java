package com.project.EventAPI.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import com.project.EventAPI.entity.Evento;

public interface EventRepository extends JpaRepository<Evento, Long> {
  boolean existsByIdAndOwnerId(Long id, Long ownerId);
  Page<Evento> findByOwnerId(Long ownerId, Pageable pageable);

  @Query(value = "SELECT EXISTS(SELECT FROM eventos_aud WHERE id = ?1 AND usuario_id = ?2)", nativeQuery = true)
  boolean hasHistory(Long id, Long ownerId);
}
