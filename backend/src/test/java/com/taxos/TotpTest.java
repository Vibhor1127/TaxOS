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
}
