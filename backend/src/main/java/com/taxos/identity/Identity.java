package com.taxos.identity;
import jakarta.persistence.*;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.Instant; import java.util.*;

@Entity @Table(name="app_user")
class AppUser {
  @Id UUID id; @Column(unique=true,nullable=false) String username;
  @Column(name="password_hash",nullable=false) String passwordHash;
  @Column(nullable=false) String role; boolean enabled=true;
  @Column(name="failed_logins") int failedLogins;
  @Column(name="locked_until") Instant lockedUntil;
  @Column(name="created_at",insertable=false,updatable=false) Instant createdAt;
  protected AppUser(){}
  AppUser(String u,String p,String r){id=UUID.randomUUID();username=u;passwordHash=p;role=r;}
}
interface AppUserRepository extends JpaRepository<AppUser,UUID>{ Optional<AppUser> findByUsername(String u); }

@Entity @Table(name="user_session")
class UserSession {
  @Id UUID id; @Column(name="user_id",nullable=false) UUID userId;
  @Column(name="token_hash",unique=true,nullable=false) String tokenHash;
  @Column(name="csrf_token",nullable=false) String csrfToken;
  @Column(nullable=false) String state;
  @Column(name="expires_at",nullable=false) Instant expiresAt;
  @Column(name="revoked_at") Instant revokedAt;
  @Column(name="created_at",insertable=false,updatable=false) Instant createdAt;
  protected UserSession(){}
  UserSession(UUID u,String th,String csrf,String st,Instant exp){id=UUID.randomUUID();userId=u;tokenHash=th;csrfToken=csrf;state=st;expiresAt=exp;}
}
interface UserSessionRepository extends JpaRepository<UserSession,UUID>{
  Optional<UserSession> findByTokenHash(String h);
  java.util.List<UserSession> findByUserIdAndRevokedAtIsNull(UUID userId);
}

@Entity @Table(name="mfa_credential")
class MfaCredential {
  @Id @Column(name="user_id") UUID userId;
  @Column(name="secret_encrypted",nullable=false) String secretEncrypted;
  @Column(name="pending_secret_encrypted") String pendingSecretEncrypted;
  boolean enabled; @Column(name="enrolled_at") Instant enrolledAt;
  @Column(name="pending_session_id") UUID pendingSessionId;
  @Column(name="pending_expires_at") Instant pendingExpiresAt;
  @Column(name="last_used_counter") long lastUsedCounter=-1;
  @Column(name="failed_attempts") int failedAttempts;
  @Column(name="locked_until") Instant lockedUntil;
  @Column(name="updated_at") Instant updatedAt=Instant.now();
  protected MfaCredential(){}
  MfaCredential(UUID u,String pending){userId=u;secretEncrypted="";pendingSecretEncrypted=pending;}
}
interface MfaCredentialRepository extends JpaRepository<MfaCredential,UUID>{}

@Entity @Table(name="mfa_recovery_code")
class RecoveryCode {
  @Id UUID id; @Column(name="user_id",nullable=false) UUID userId;
  @Column(name="code_hash",nullable=false) String codeHash;
  @Column(name="used_at") Instant usedAt;
  @Column(name="created_at",insertable=false,updatable=false) Instant createdAt;
  protected RecoveryCode(){}
  RecoveryCode(UUID u,String h){id=UUID.randomUUID();userId=u;codeHash=h;}
}
interface RecoveryCodeRepository extends JpaRepository<RecoveryCode,UUID>{
  java.util.List<RecoveryCode> findByUserIdAndUsedAtIsNull(UUID u);
  void deleteByUserId(UUID u);
  /** Atomic single-use consumption: exactly one concurrent caller wins. */
  @org.springframework.data.jpa.repository.Modifying
  @org.springframework.data.jpa.repository.Query(
    "UPDATE RecoveryCode r SET r.usedAt=CURRENT_TIMESTAMP WHERE r.userId=:userId AND r.codeHash=:hash AND r.usedAt IS NULL")
  int consumeAtomically(@org.springframework.data.repository.query.Param("userId") UUID userId,
                        @org.springframework.data.repository.query.Param("hash") String hash);
}
