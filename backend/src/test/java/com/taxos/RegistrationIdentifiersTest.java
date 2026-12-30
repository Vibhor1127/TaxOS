package com.taxos;

import com.taxos.office.RegistrationIdentifiers;
import java.lang.reflect.Constructor;
import java.security.MessageDigest;
import java.util.Base64;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;
import org.springframework.core.env.Environment;
import org.springframework.mock.env.MockEnvironment;
import static org.junit.jupiter.api.Assertions.*;

/** PAN/GSTIN protection: format checks, keyed lookup, encryption, production key guard. Synthetic values only. */
class RegistrationIdentifiersTest {
  static final String GSTIN = "09ZZZPZ0000Z1Z8"; // synthetic, valid check character
  static final String PAN = "ZZZPZ0000Z";        // synthetic

  static RegistrationIdentifiers create(String lookup, String enc, String... profiles) throws Exception {
    MockEnvironment env = new MockEnvironment(); env.setActiveProfiles(profiles);
    Constructor<RegistrationIdentifiers> c = RegistrationIdentifiers.class
        .getDeclaredConstructor(String.class, String.class, Environment.class);
    c.setAccessible(true);
    try { return c.newInstance(lookup, enc, env); }
    catch (java.lang.reflect.InvocationTargetException e) { throw (Exception) e.getCause(); }
  }

  @Test void normalisesAndValidatesFormats() {
    assertEquals(GSTIN, RegistrationIdentifiers.normalize(" 09zzz pz0000-z1z8 "));
    assertNull(RegistrationIdentifiers.validate("GSTIN", GSTIN));
    assertNull(RegistrationIdentifiers.validate("GSTIN", "27AAPFU0939F1ZV")); // published example
    assertNotNull(RegistrationIdentifiers.validate("GSTIN", "09ZZZPZ0000Z1Z7")); // wrong check char
    assertNotNull(RegistrationIdentifiers.validate("GSTIN", "ABCD"));
    assertNull(RegistrationIdentifiers.validate("PAN", PAN));
    assertNotNull(RegistrationIdentifiers.validate("PAN", "ZZZXZ0000Z")); // invalid holder type
    assertNotNull(RegistrationIdentifiers.validate("PAN", "ZZZPZ000Z"));
    assertNull(RegistrationIdentifiers.validate("TAN", "ZZZZ00000Z"));
    assertNotNull(RegistrationIdentifiers.validate("OTHER", "AB"));
  }

  @Test void lookupIsKeyedAndCiphertextRoundTrips() throws Exception {
    RegistrationIdentifiers ids = create("", "", "test");
    String plainSha = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(PAN.getBytes()));
    String lookup = ids.lookup("PAN", PAN);
    assertNotEquals(plainSha, lookup);
    assertEquals(lookup, ids.lookup("PAN", PAN));
    String ct = ids.encrypt("PAN", PAN);
    assertNotEquals(ct, ids.encrypt("PAN", PAN)); // random IV
    assertFalse(ct.contains(PAN));
    assertEquals(PAN, ids.decrypt("PAN", ct));
    assertThrows(IllegalStateException.class, () -> ids.decrypt("GSTIN", ct)); // bound to type
    RegistrationIdentifiers other = create(key(1), key(2), "prod");
    assertNotEquals(lookup, other.lookup("PAN", PAN));
  }

  @Test void keysRequiredOutsideDevTestAndMustDiffer() {
    assertThrows(IllegalStateException.class, () -> create("", "", "prod"));
    assertThrows(IllegalStateException.class, () -> create("", ""));
    assertThrows(IllegalStateException.class, () -> create(key(1), key(1), "prod"));
    assertThrows(IllegalStateException.class, () -> create("c2hvcnQ=", key(2), "prod"));
  }

  static String key(int seed) {
    byte[] k = new byte[32]; java.util.Arrays.fill(k, (byte) seed);
    return Base64.getEncoder().encodeToString(k);
  }
}
