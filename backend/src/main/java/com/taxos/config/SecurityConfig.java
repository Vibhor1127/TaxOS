package com.taxos.config;
import com.taxos.identity.*;
import jakarta.servlet.*; import jakarta.servlet.http.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.core.env.Environment;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.*;
import org.springframework.web.filter.OncePerRequestFilter;
import org.slf4j.MDC;
import java.io.IOException; import java.util.*;

@Configuration
public class SecurityConfig {
  @Bean java.time.Clock clock(){ return java.time.Clock.systemUTC(); }
  @Bean PasswordEncoder passwordEncoder(){ return new BCryptPasswordEncoder(12); }

  /** Insecure cookies only in explicitly local dev/test. No MFA bypass exists. */
  @Bean String cookieGuard(@Value("${taxos.session.cookie-secure:true}") boolean secure, Environment env){
    List<String> profiles=Arrays.asList(env.getActiveProfiles());
    if(!secure && (profiles.contains("prod") || (!profiles.contains("dev") && !profiles.contains("test"))))
      throw new IllegalStateException("Insecure session cookies are prohibited outside dev/test");
    return "ok";
  }

  @Bean SecurityFilterChain filterChain(HttpSecurity http, SessionAuthFilter sessionFilter) throws Exception {
    http
      .csrf(csrf -> csrf.disable()) // enforced by SessionAuthFilter double-submit check (same-origin)
      .cors(cors -> cors.configurationSource(req -> null)) // same-origin only; cross-origin denied by default
      .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
      .authorizeHttpRequests(a -> a
        .requestMatchers("/actuator/health/**","/actuator/info","/api/auth/login").permitAll()
        .requestMatchers("/api/admin/**","/api/guardian/**").hasRole("ADMIN")
        .requestMatchers("/api/**").authenticated()
        .anyRequest().denyAll())
      .exceptionHandling(e -> e
        .authenticationEntryPoint((req,res,ex)->{res.setStatus(401);res.setContentType("application/json");res.getWriter().write("{\"error\":\"unauthenticated\"}");})
        .accessDeniedHandler((req,res,ex)->{res.setStatus(403);res.setContentType("application/json");res.getWriter().write("{\"error\":\"forbidden\"}");}))
      .addFilterBefore(sessionFilter, UsernamePasswordAuthenticationFilter.class);
    return http.build();
  }
}
