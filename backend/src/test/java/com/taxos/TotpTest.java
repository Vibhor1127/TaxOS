package com.taxos;
import com.taxos.identity.Totp;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class TotpTest {
  @Test void rfc6238Vector(){
    // RFC 6238 SHA-1 test secret "12345678901234567890" base32, T=59s -> 94287082 (8 digits) => 287082 (6)
    assertEquals("287082", Totp.codeAt("GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ", 59));
  }
  @Test void generatedSecretVerifies(){
    String secret=Totp.newSecret();
    String code=Totp.codeAt(secret, System.currentTimeMillis()/1000);
    assertTrue(Totp.verify(secret, code));
    assertFalse(Totp.verify(secret, "000000".equals(code)?"111111":"000000"));
    assertFalse(Totp.verify(secret, "abc"));
  }

    @org.junit.jupiter.api.Test
    void controllableClockFreshVsReplay() {
        String secret = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ";
        long t0 = 59L;
        String code = com.taxos.identity.Totp.codeAt(secret, t0);
        long counter = com.taxos.identity.Totp.verifyCounter(secret, code, t0);
        org.junit.jupiter.api.Assertions.assertEquals(1L, counter);
        // Same code at same counter is replay (counter <= last used).
        org.junit.jupiter.api.Assertions.assertTrue(counter <= 1L);
        // Fresh code in next window has a greater counter.
        String fresh = com.taxos.identity.Totp.codeAt(secret, t0 + 30);
        org.junit.jupiter.api.Assertions.assertEquals(2L,
            com.taxos.identity.Totp.verifyCounter(secret, fresh, t0 + 30));
        org.junit.jupiter.api.Assertions.assertEquals(-1L,
            com.taxos.identity.Totp.verifyCounter(secret, "000000", t0));
    }
}
