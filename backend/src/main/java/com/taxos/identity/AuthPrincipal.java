package com.taxos.identity;
import java.util.UUID;
public record AuthPrincipal(UUID userId,String username,String role,String sessionState,UUID sessionId) {
  public boolean isAdmin(){ return "ADMIN".equals(role); }
  public boolean fullyAuthenticated(){ return "ACTIVE".equals(sessionState); }
}
