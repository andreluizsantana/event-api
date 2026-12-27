package com.project.EventAPI.security;

import com.project.EventAPI.exception.EventNotFoundException;
import com.project.EventAPI.repository.EventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class Ownership {
  private final EventRepository events;

  public boolean check(Long id) {
    if (!CurrentUser.admin() && !events.existsByIdAndOwnerId(id, CurrentUser.id())) {
      throw new EventNotFoundException(id);
    }
    return true;
  }

  public boolean history(Long id) {
    if (!CurrentUser.admin() && !events.hasHistory(id, CurrentUser.id())) {
      throw new EventNotFoundException(id);
    }
    return true;
  }
}
