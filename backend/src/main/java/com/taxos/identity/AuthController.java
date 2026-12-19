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
public class AuthController {
  private final AppUserRepository users; private final UserSessionRepository sessions;
  private final MfaCredentialRepository mfa; private final RecoveryCodeRepository recovery;
  private final PasswordEncoder encoder; private final SecretCrypto crypto; private final AuditService audit;
  private final boolean cookieSecure; private final boolean devBypass; private final Environment env;
  AuthController(AppUserRepository u,UserSessionRepository s,MfaCredentialRepository m,RecoveryCodeRepository r,
      PasswordEncoder e,SecretCrypto c,AuditService a,
      @Value("${taxos.session.cookie-secure:true}") boolean cs,
      @Value("${taxos.mfa.dev-bypass-enabled:false}") boolean bypass,Environment env){
    users=u;sessions=s;mfa=m;recovery=r;encoder=e;crypto=c;audit=a;cookieSecure=cs;devBypass=bypass;this.env=env;}

  public record LoginRequest(@NotBlank String username,@NotBlank String password) {}
  public record CodeRequest(@NotBlank String code) {}
  public record PasswordRequest(@NotBlank String password) {}

  @PostMapping("/login") @Transactional
  public ResponseEntity<?> login(@Valid @RequestBody LoginRequest req,HttpServletResponse res){
    Optional<AppUser> found=users.findByUsername(req.username());
    if(found.isEmpty()){ audit.record(null,"LOGIN","DENIED","Unknown user"); return unauthorized("invalid_credentials"); }
    AppUser u=found.get();
    if(u.lockedUntil!=null&&u.lockedUntil.isAfter(Instant.now())){
      audit.record(u.id,"LOGIN","DENIED","Account locked"); return ResponseEntity.status(423).body(Map.of("error","account_locked")); }
    if(!u.enabled||!encoder.matches(req.password(),u.passwordHash)){
      u.failedLogins++; if(u.failedLogins>=5){u.lockedUntil=Instant.now().plus(Duration.ofMinutes(15));u.failedLogins=0;}
      users.save(u); audit.record(u.id,"LOGIN","DENIED","Bad password"); return unauthorized("invalid_credentials"); }
    u.failedLogins=0; u.lockedUntil=null; users.save(u);
    String state="ACTIVE";
    if("ADMIN".equals(u.role)&&!bypassActive()){
      Optional<MfaCredential> cred=mfa.findById(u.id);
      state=(cred.isPresent()&&cred.get().enabled)?"MFA_PENDING":"MFA_ENROLLMENT_REQUIRED";
    }
    issueSession(u,state,res);
    audit.record(u.id,"LOGIN","SUCCESS","State "+state);
    return ResponseEntity.ok(Map.of("username",u.username,"role",u.role,"state",state));
  }

  private boolean bypassActive(){
    return devBypass&&Arrays.asList(env.getActiveProfiles()).contains("dev");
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
    sessions.findById(p.sessionId()).ifPresent(s->{s.revokedAt=Instant.now();sessions.save(s);});
    audit.record(p.userId(),"LOGOUT","SUCCESS","Session revoked");
    res.addHeader(HttpHeaders.SET_COOKIE,SessionAuthFilter.SESSION_COOKIE+"=; Path=/; Max-Age=0; SameSite=Lax"+(cookieSecure?"; Secure":"")+"; HttpOnly");
    return ResponseEntity.ok(Map.of("status","logged_out"));
  }

  /** Secure enrolment: re-authentication required; secret shown once. */
  @PostMapping("/mfa/enroll") @Transactional
  public ResponseEntity<?> enroll(Authentication auth,@Valid @RequestBody PasswordRequest req){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    AppUser u=users.findById(p.userId()).orElseThrow();
    if(!encoder.matches(req.password(),u.passwordHash)){
      audit.record(u.id,"MFA_ENROLL","DENIED","Re-authentication failed"); return unauthorized("invalid_credentials"); }
    String secret=Totp.newSecret();
    MfaCredential cred=mfa.findById(u.id).orElseGet(()->new MfaCredential(u.id,crypto.encrypt(secret)));
    cred.pendingSecretEncrypted=crypto.encrypt(secret); cred.updatedAt=Instant.now(); mfa.save(cred);
    audit.record(u.id,"MFA_ENROLL","SUCCESS","Enrolment started");
    return ResponseEntity.ok(Map.of("secret",secret,
      "otpauthUri","otpauth://totp/TaxOS:"+u.username+"?secret="+secret+"&issuer=TaxOS&digits=6&period=30"));
  }

  @PostMapping("/mfa/enroll/confirm") @Transactional
  public ResponseEntity<?> confirmEnroll(Authentication auth,@Valid @RequestBody CodeRequest req,HttpServletResponse res){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    AppUser u=users.findById(p.userId()).orElseThrow();
    Optional<MfaCredential> found=mfa.findById(u.id);
    if(found.isEmpty()||found.get().pendingSecretEncrypted==null) return unauthorized("enrollment_not_started");
    MfaCredential cred=found.get();
    String secret=crypto.decrypt(cred.pendingSecretEncrypted);
    if(!Totp.verify(secret,req.code())){ audit.record(u.id,"MFA_ENROLL_CONFIRM","DENIED","Bad code"); return unauthorized("invalid_code"); }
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
    Optional<MfaCredential> cred=mfa.findById(u.id).filter(c->c.enabled);
    boolean ok=false; boolean usedRecovery=false;
    if(cred.isPresent()&&Totp.verify(crypto.decrypt(cred.get().secretEncrypted),req.code())) ok=true;
    if(!ok){
      for(RecoveryCode rc:recovery.findByUserIdAndUsedAtIsNull(u.id)){
        if(MessageDigestEquals(rc.codeHash,SecretCrypto.hashToken(req.code()))){
          rc.usedAt=Instant.now(); recovery.save(rc); ok=true; usedRecovery=true; break; } }
    }
    if(!ok){ audit.record(u.id,"MFA_VERIFY","DENIED","Bad code"); return unauthorized("invalid_code"); }
    revokeAllSessions(u.id); issueSession(u,"ACTIVE",res);
    audit.record(u.id,"MFA_VERIFY","SUCCESS",usedRecovery?"Recovery code used; sessions rotated":"TOTP verified; sessions rotated");
    return ResponseEntity.ok(Map.of("status","authenticated","recoveryCodeUsed",usedRecovery));
  }
  private boolean MessageDigestEquals(String a,String b){
    return java.security.MessageDigest.isEqual(a.getBytes(),b.getBytes()); }

  @PostMapping("/sessions/revoke-all") @Transactional
  public ResponseEntity<?> revokeAll(Authentication auth){
    AuthPrincipal p=(AuthPrincipal)auth.getPrincipal();
    int n=revokeAllSessions(p.userId());
    audit.record(p.userId(),"SESSION_REVOKE_ALL","SUCCESS",n+" sessions revoked");
    return ResponseEntity.ok(Map.of("revoked",n));
  }
  private int revokeAllSessions(UUID userId){
    var list=sessions.findByUserIdAndRevokedAtIsNull(userId);
    list.forEach(s->s.revokedAt=Instant.now()); sessions.saveAll(list); return list.size();
  }
}
