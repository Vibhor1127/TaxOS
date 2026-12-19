package com.taxos.identity;
import jakarta.servlet.*; import jakarta.servlet.http.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.slf4j.MDC;
import java.io.IOException; import java.time.Instant; import java.util.*;

/** Opaque server-managed session cookie + double-submit CSRF for mutations. */
@Component
public class SessionAuthFilter extends OncePerRequestFilter {
  public static final String SESSION_COOKIE="TAXOS_SESSION";
  public static final String CSRF_COOKIE="TAXOS_CSRF";
  private final UserSessionRepository sessions; private final AppUserRepository users;
  private final String allowedOrigin;
  SessionAuthFilter(UserSessionRepository s,AppUserRepository u,
      @org.springframework.beans.factory.annotation.Value("${taxos.allowed-origin:}") String allowedOrigin){
    sessions=s;users=u;this.allowedOrigin=allowedOrigin;}

  @Override protected void doFilterInternal(HttpServletRequest req,HttpServletResponse res,FilterChain chain)
      throws ServletException,IOException {
    String cid=req.getHeader("X-Correlation-Id");
    if(cid==null||!cid.matches("[A-Za-z0-9._-]{1,64}")) cid=UUID.randomUUID().toString();
    MDC.put("correlationId", cid);
    res.setHeader("X-Correlation-Id",MDC.get("correlationId"));
    try{
      // Cross-origin rejection: Origin, when present, must match Host (same-origin topology).
      String origin=req.getHeader("Origin");
      if(origin!=null){
        try{
          java.net.URI o=java.net.URI.create(origin);
          boolean ok;
          if(allowedOrigin!=null&&!allowedOrigin.isBlank()){
            java.net.URI a=java.net.URI.create(allowedOrigin);
            int oPort=o.getPort()==-1?("https".equals(o.getScheme())?443:80):o.getPort();
            int aPort=a.getPort()==-1?("https".equals(a.getScheme())?443:80):a.getPort();
            ok=a.getScheme().equalsIgnoreCase(o.getScheme())
              &&a.getHost().equalsIgnoreCase(o.getHost())&&aPort==oPort;
          } else {
            ok=o.getHost()!=null&&o.getHost().equalsIgnoreCase(req.getServerName())
              &&(o.getPort()==-1||o.getPort()==req.getServerPort())
              &&req.getScheme().equalsIgnoreCase(o.getScheme());
          }
          if(!ok){
            res.setStatus(403);res.setContentType("application/json");
            res.getWriter().write("{\"error\":\"cross_origin_denied\"}");return;
          }
        }catch(Exception e){
          res.setStatus(403);res.setContentType("application/json");
          res.getWriter().write("{\"error\":\"cross_origin_denied\"}");return;
        }
      }
      String token=cookie(req,SESSION_COOKIE);
      if(token!=null){
        Optional<UserSession> found=sessions.findByTokenHash(SecretCrypto.hashToken(token))
          .filter(s->s.revokedAt==null&&s.expiresAt.isAfter(Instant.now()));
        if(found.isPresent()){
          UserSession s=found.get();
          Optional<AppUser> user=users.findById(s.userId).filter(u->u.enabled);
          if(user.isPresent()){
            AppUser u=user.get();
            // CSRF: every mutation except login requires matching header token.
            boolean mutation=!Set.of("GET","HEAD","OPTIONS").contains(req.getMethod());
            if(mutation&&!req.getRequestURI().endsWith("/api/auth/login")){
              String header=req.getHeader("X-CSRF-Token");
              if(header==null||!MessageDigestEquals.equals(header,s.csrfToken)){
                res.setStatus(403);res.setContentType("application/json");
                res.getWriter().write("{\"error\":\"csrf_validation_failed\"}");return;
              }
            }
            // Explicit state machine: pending sessions reach ONLY allowlisted endpoints.
            java.util.Set<String> allowed = switch(s.state){
              case "MFA_PENDING" -> java.util.Set.of("/api/auth/me","/api/auth/mfa/verify","/api/auth/logout");
              case "MFA_ENROLLMENT_REQUIRED" -> java.util.Set.of("/api/auth/me","/api/auth/mfa/enroll","/api/auth/mfa/enroll/confirm","/api/auth/logout");
              default -> null;
            };
            if(allowed!=null&&!allowed.contains(req.getRequestURI())){
              res.setStatus(403);res.setContentType("application/json");
              res.getWriter().write("{\"error\":\"mfa_required\",\"state\":\""+s.state+"\"}");return;
            }
            AuthPrincipal principal=new AuthPrincipal(u.id,u.username,u.role,s.state,s.id);
            var auth=new UsernamePasswordAuthenticationToken(principal,null,
              List.of(new SimpleGrantedAuthority("ROLE_"+u.role)));
            SecurityContextHolder.getContext().setAuthentication(auth);
          }
        }
      }
      chain.doFilter(req,res);
    } finally { MDC.remove("correlationId"); }
  }
  static String cookie(HttpServletRequest req,String name){
    if(req.getCookies()==null) return null;
    for(Cookie c:req.getCookies()) if(name.equals(c.getName())) return c.getValue();
    return null;
  }
  static final class MessageDigestEquals{
    static boolean equals(String a,String b){
      return java.security.MessageDigest.isEqual(a.getBytes(),b.getBytes());
    }
  }
}
