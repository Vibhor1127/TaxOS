package com.taxos.platform;
import com.taxos.identity.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.*;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.slf4j.*;
import java.util.Arrays;
/** Synthetic seed users ONLY. Enabled explicitly, never in prod. Passwords are
 *  documented synthetic development values, not real credentials. */
@Component
public class SyntheticSeed implements CommandLineRunner {
  private static final Logger log=LoggerFactory.getLogger(SyntheticSeed.class);
  private final boolean enabled; private final Environment env;
  private final org.springframework.jdbc.core.JdbcTemplate jdbc; private final PasswordEncoder encoder;
  SyntheticSeed(@Value("${taxos.seed.synthetic-enabled:false}") boolean enabled,Environment env,
      org.springframework.jdbc.core.JdbcTemplate jdbc,PasswordEncoder encoder){
    this.enabled=enabled;this.env=env;this.jdbc=jdbc;this.encoder=encoder;}
  @Override public void run(String... args){
    if(!enabled) return;
    if(Arrays.asList(env.getActiveProfiles()).contains("prod")) // prod anywhere wins, even mixed with dev/test
      throw new IllegalStateException("Synthetic seed is prohibited in production");
    seedUser("admin.synthetic","Synthetic-Admin-Only-1!","ADMIN");
    seedUser("staff.synthetic","Synthetic-Staff-Only-1!","STAFF");
    Integer count=jdbc.queryForObject("SELECT count(*) FROM sample_resource",Integer.class);
    if(count==null||count==0){
      java.util.UUID id=java.util.UUID.randomUUID();
      jdbc.update("INSERT INTO sample_resource(id,name,state,synthetic) VALUES (?,?,?,TRUE)",id,"SYNTHETIC sample resource","DRAFT");
      log.info("Seeded SYNTHETIC sample resource {}",id);
    }
    log.warn("SYNTHETIC seed users enabled (development only)");
  }
  private void seedUser(String username,String password,String role){
    Integer count=jdbc.queryForObject("SELECT count(*) FROM app_user WHERE username=?",Integer.class,username);
    if(count==null||count==0)
      jdbc.update("INSERT INTO app_user(id,username,password_hash,role) VALUES (?,?,?,?)",
        java.util.UUID.randomUUID(),username,encoder.encode(password),role);
  }
}
