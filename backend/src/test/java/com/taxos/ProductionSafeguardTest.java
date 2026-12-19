package com.taxos;
import com.taxos.config.SecurityConfig;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import static org.junit.jupiter.api.Assertions.*;
import java.lang.reflect.Method;
class ProductionSafeguardTest {
  @Test void insecureCookiesProhibitedOutsideDevTest() throws Exception {
    SecurityConfig cfg=new SecurityConfig();
    Method m=SecurityConfig.class.getDeclaredMethod("cookieGuard",boolean.class,
        org.springframework.core.env.Environment.class);
    m.setAccessible(true);
    MockEnvironment prod=new MockEnvironment(); prod.setActiveProfiles("prod");
    assertThrows(Exception.class,()->m.invoke(cfg,false,prod));
    MockEnvironment none=new MockEnvironment();
    assertThrows(Exception.class,()->m.invoke(cfg,false,none));
    MockEnvironment dev=new MockEnvironment(); dev.setActiveProfiles("dev");
    assertEquals("ok",m.invoke(cfg,false,dev));
    assertEquals("ok",m.invoke(cfg,true,prod));
  }
}
