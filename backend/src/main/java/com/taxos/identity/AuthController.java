package com.taxos.identity;
import com.taxos.audit.AuditService;
import jakarta.servlet.http.*;
import jakarta.validation.Valid; import jakarta.validation.constraints.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import java.security.SecureRandom; import java.time.*; import java.util.*;

@RestController @RequestMapping("/api/auth")
@org.springframework.transaction.annotation.Transactional
public class AuthController {
  private final AppUserRepository users; private final UserSessionRepository sessions;
  private final MfaCredentialRepository mfa; private final RecoveryCodeRepository recovery;
  private final PasswordEncoder encoder; private final SecretCrypto crypto; private final AuditService audit;
  private final boolean cookieSecure; private final Environment env; private final java.time.Clock clock;
  AuthController(AppUserRepository u,UserSessionRepository s,MfaCredentialRepository m,RecoveryCodeRepository r,
      PasswordEncoder e,SecretCrypto c,AuditService a,
      @Value("${taxos.session.cookie-secure:true}") boolean cs,Environment env,java.time.Clock clock){
    users=u;sessions=s;mfa=m;recovery=r;encoder=e;crypto=c;audit=a;cookieSecure=cs;this.env=env;this.clock=clock;}

  public record LoginRequest(@NotBlank String username,@NotBlank String password) {}
  public record CodeRequest(@NotBlank String code) {}
  public record PasswordRequest(@NotBlank String password) {}
  /** Replacement of an enrolled factor additionally requires current-factor proof. */
  public record EnrollRequest(@NotBlank String password, String currentCode) {}

  @PostMapping("/login") @Transactional
  public ResponseEntity<?> login(@Valid @RequestBody LoginRequest req,HttpServletResponse res){
    Optional<AppUser> found=users.findByUsernameForUpdate(req.username()); // row lock: throttling concurrency-safe
    if(found.isEmpty()){ audit.record(null,"LOGIN","DENIED","Unknown user"); return unauthorized("invalid_credentials"); }
    AppUser u=found.get();
    if(u.lockedUntil!=null&&u.lockedUntil.isAfter(Instant.now())){
      audit.record(u.id,"LOGIN","DENIED","Account locked"); return ResponseEntity.status(423).body(Map.of("error","account_locked")); }
    if(!u.enabled||!encoder.matches(req.password(),u.passwordHash)){
      u.failedLogins++; if(u.failedLogins>=5){u.lockedUntil=Instant.now().plus(Duration.ofMinutes(15));u.failedLogins=0;}
      users.save(u); audit.record(u.id,"LOGIN","DENIED","Bad password"); return unauthorized("invalid_credentials"); }
    u.failedLogins=0; u.lockedUntil=null; users.save(u);
    String state="ACTIVE";
    if("ADMIN".equals(u.role)){
      Optional<MfaCredential> cred=mfa.findById(u.id);
      state=(cred.isPresent()&&cred.get().enabled)?"MFA_PENDING":"MFA_ENROLLMENT_REQUIRED";
    }
    issueSession(u,state,res);
    audit.record(u.id,"LOGIN","SUCCESS","State "+state);
    return ResponseEntity.ok(Map.of("username",u.username,"role",u.role,"state",state));
  }

  private void issueSession(AppUser u,String state,HttpServletResponse res){
    String token=randomToken(), csrf=randomToken();
    sessions.save(new UserSession(u.id,SecretCrypto.hashToken(token),csrf,state,Instant.now().plus(Duration.ofHours(12))));
    res.addHeader(HttpHeaders.SET_COOKIE,cookie(SessionAuthFilter.SESSION_COOKIE,token,true));
    res.addHeader(HttpHeaders.SET_COOKIE,cookie(SessionAuthFilter.CSRF_COOKIE,csrf,false));
  }
  private String cookie(String name,String value,boolean httpOnly){
    return name+"="+value+"; Path=/; Max-Age=43200; SameSite=Lax"+(cookieSecure?"; Secure":"")+(httpOnly?"; HttpOnly":"");
  }
  static String randomToken(){ byte[] b=new byte[32]; new SecureRandom().nextBytes(b);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(b); }
  private ResponseEntity<?> unauthorized(String e){ return ResponseEntity.status(401).body(Map.of("error",e)); }

  @GetMapping("/me")
  public Map<String,Object> me(Authentication auth){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    return Map.of("username",p.username(),"role",p.role(),"state",p.sessionState());
  }

  @PostMapping("/logout") @Transactional
  public ResponseEntity<?> logout(Authentication auth,HttpServletResponse res){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    sessions.revokeOne(p.sessionId()); // atomic conditional update
    audit.record(p.userId(),"LOGOUT","SUCCESS","Session revoked");
    res.addHeader(HttpHeaders.SET_COOKIE,SessionAuthFilter.SESSION_COOKIE+"=; Path=/; Max-Age=0; SameSite=Lax"+(cookieSecure?"; Secure":"")+"; HttpOnly");
    return ResponseEntity.ok(Map.of("status","logged_out"));
  }

  /** Secure enrolment: re-authentication required; secret shown once. */
  @PostMapping("/mfa/enroll") @Transactional
  public ResponseEntity<?> enroll(Authentication auth,@Valid @RequestBody EnrollRequest req){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    // Lock user row first (consistent lock order) so concurrent enrollment/
    // replacement for the same account serialize, including first-time
    // enrollment where no credential row exists yet to lock.
    AppUser u=users.findByUsernameForUpdate(
        users.findById(p.userId()).orElseThrow().username).orElseThrow();
    if(!encoder.matches(req.password(),u.passwordHash)){
      audit.record(u.id,"MFA_ENROLL","DENIED","Re-authentication failed"); return unauthorized("invalid_credentials"); }
    Optional<MfaCredential> existing=mfa.findByIdForUpdate(u.id).filter(c->c.enabled);
    if(existing.isPresent()){
      // Replacing an enrolled factor: require existing-factor verification + ACTIVE session.
      if(!p.fullyAuthenticated()){ audit.record(u.id,"MFA_REPLACE","DENIED","Replacement requires fully authenticated session");
        return ResponseEntity.status(403).body(Map.of("error","mfa_replacement_requires_active_session")); }
      MfaCredential cred0=existing.get();
      long counter=req.currentCode()==null?-1:Totp.verifyCounter(crypto.decrypt(cred0.secretEncrypted),req.currentCode(),clock.instant().getEpochSecond());
      boolean recoveryOk=req.currentCode()!=null&&recovery.consumeAtomically(u.id,SecretCrypto.hashToken(req.currentCode()))==1;
      if(counter<=cred0.lastUsedCounter&&!recoveryOk){
        audit.record(u.id,"MFA_REPLACE","DENIED","Existing-factor verification failed");
        return unauthorized("existing_factor_verification_failed"); }
      if(counter>cred0.lastUsedCounter) cred0.lastUsedCounter=counter;
    }
    String secret=Totp.newSecret();
    MfaCredential cred=mfa.findByIdForUpdate(u.id).orElseGet(()->new MfaCredential(u.id,crypto.encrypt(secret)));
    cred.pendingSecretEncrypted=crypto.encrypt(secret);
    cred.pendingSessionId=p.sessionId();
    cred.pendingExpiresAt=Instant.now().plus(Duration.ofMinutes(10));
    cred.updatedAt=Instant.now(); mfa.save(cred);
    audit.record(u.id,"MFA_ENROLL","SUCCESS","Enrolment started");
    return ResponseEntity.ok(Map.of("secret",secret,
      "otpauthUri","otpauth://totp/TaxOS:"+u.username+"?secret="+secret+"&issuer=TaxOS&digits=6&period=30"));
  }

  @PostMapping("/mfa/enroll/confirm") @Transactional
  public ResponseEntity<?> confirmEnroll(Authentication auth,@Valid @RequestBody CodeRequest req,HttpServletResponse res){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    AppUser u=users.findById(p.userId()).orElseThrow();
    Optional<MfaCredential> found=mfa.findByIdForUpdate(u.id); // row lock: confirm concurrency-safe
    if(found.isEmpty()||found.get().pendingSecretEncrypted==null) return unauthorized("enrollment_not_started");
    MfaCredential cred=found.get();
    if(cred.lockedUntil!=null&&cred.lockedUntil.isAfter(Instant.now()))
      return ResponseEntity.status(423).body(Map.of("error","mfa_locked"));
    if(!p.sessionId().equals(cred.pendingSessionId)||cred.pendingExpiresAt==null
        ||cred.pendingExpiresAt.isBefore(Instant.now())){
      cred.pendingSecretEncrypted=null; cred.pendingSessionId=null; cred.pendingExpiresAt=null; mfa.save(cred);
      audit.record(u.id,"MFA_ENROLL_CONFIRM","DENIED","Pending enrollment not bound to session or expired");
      return unauthorized("enrollment_expired_or_unbound"); }
    String secret=crypto.decrypt(cred.pendingSecretEncrypted);
    long counter=Totp.verifyCounter(secret,req.code(),clock.instant().getEpochSecond());
    if(counter<0){ registerMfaFailure(cred); audit.record(u.id,"MFA_ENROLL_CONFIRM","DENIED","Bad code"); return unauthorized("invalid_code"); }
    cred.lastUsedCounter=counter; cred.failedAttempts=0; cred.lockedUntil=null;
    cred.pendingSessionId=null; cred.pendingExpiresAt=null;
    cred.secretEncrypted=cred.pendingSecretEncrypted; cred.pendingSecretEncrypted=null;
    cred.enabled=true; cred.enrolledAt=Instant.now(); cred.updatedAt=Instant.now(); mfa.save(cred);
    List<String> codes=new ArrayList<>();
    recovery.deleteByUserId(u.id);
    for(int i=0;i<8;i++){ String code=randomToken().substring(0,12); codes.add(code);
      recovery.save(new RecoveryCode(u.id,SecretCrypto.hashToken(code))); }
    revokeAllSessions(u.id); issueSession(u,"ACTIVE",res);
    audit.record(u.id,"MFA_ENROLL_CONFIRM","SUCCESS","MFA enabled; recovery codes issued; sessions rotated");
    return ResponseEntity.ok(Map.of("status","mfa_enabled","recoveryCodes",codes));
  }

  @PostMapping("/mfa/verify") @Transactional
  public ResponseEntity<?> verify(Authentication auth,@Valid @RequestBody CodeRequest req,HttpServletResponse res){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    AppUser u=users.findById(p.userId()).orElseThrow();
    Optional<MfaCredential> credOpt=mfa.findByIdForUpdate(u.id).filter(c->c.enabled); // row lock: verify/replay concurrency-safe
    if(credOpt.isPresent()&&credOpt.get().lockedUntil!=null&&credOpt.get().lockedUntil.isAfter(Instant.now()))
      return ResponseEntity.status(423).body(Map.of("error","mfa_locked"));
    boolean ok=false; boolean usedRecovery=false;
    if(credOpt.isPresent()){
      MfaCredential cred=credOpt.get();
      long counter=Totp.verifyCounter(crypto.decrypt(cred.secretEncrypted),req.code(),clock.instant().getEpochSecond());
      if(counter>cred.lastUsedCounter){ cred.lastUsedCounter=counter; cred.failedAttempts=0; cred.lockedUntil=null; mfa.save(cred); ok=true; }
      else if(counter>=0){ audit.record(u.id,"MFA_VERIFY","DENIED","TOTP replay rejected"); }
    }
    if(!ok&&recovery.consumeAtomically(u.id,SecretCrypto.hashToken(req.code()))==1){ ok=true; usedRecovery=true;
      credOpt.ifPresent(c->{c.failedAttempts=0;c.lockedUntil=null;mfa.save(c);}); }
    if(!ok){ credOpt.ifPresent(this::registerMfaFailure);
      audit.record(u.id,"MFA_VERIFY","DENIED","Bad code"); return unauthorized("invalid_code"); }
    revokeAllSessions(u.id); issueSession(u,"ACTIVE",res);
    audit.record(u.id,"MFA_VERIFY","SUCCESS",usedRecovery?"Recovery code used; sessions rotated":"TOTP verified; sessions rotated");
    return ResponseEntity.ok(Map.of("status","authenticated","recoveryCodeUsed",usedRecovery));
  }
  private void registerMfaFailure(MfaCredential cred){
    cred.failedAttempts++;
    if(cred.failedAttempts>=5){ cred.lockedUntil=Instant.now().plus(Duration.ofMinutes(15)); cred.failedAttempts=0; }
    cred.updatedAt=Instant.now(); mfa.save(cred);
  }

  @PostMapping("/sessions/revoke-all") @Transactional
  public ResponseEntity<?> revokeAll(Authentication auth){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    int n=revokeAllSessions(p.userId());
    audit.record(p.userId(),"SESSION_REVOKE_ALL","SUCCESS",n+" sessions revoked");
    return ResponseEntity.ok(Map.of("revoked",n));
  }
  private int revokeAllSessions(UUID userId){
    return sessions.revokeAllActive(userId); // atomic conditional update
  }
}
