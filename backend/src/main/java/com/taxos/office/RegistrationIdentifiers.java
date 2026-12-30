package com.taxos.office;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.regex.Pattern;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * Protection for registration identifiers (PAN, GSTIN, TAN, IEC).
 *
 * <ul>
 *   <li>Lookup value: HMAC-SHA256 under a secret key kept outside the database, so a database
 *       copy alone cannot be brute-forced back to the identifier (plain SHA-256 of a PAN with its
 *       last four characters can be reversed in seconds).</li>
 *   <li>Stored value: AES-256-GCM ciphertext under a separate key, bound to the registration type,
 *       so authorised tax workflows can recover the identifier later.</li>
 * </ul>
 * Both keys are required outside the dev/test profiles; dev/test use fixed synthetic-only keys.
 */
@Component
public class RegistrationIdentifiers {
  public static final int KEY_VERSION = 1;
  private static final String ALNUM = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ";
  private static final Pattern PAN = Pattern.compile("[A-Z]{3}[ABCEFGHJLPT][A-Z][0-9]{4}[A-Z]");
  private static final Pattern GSTIN = Pattern.compile("[0-9]{2}[A-Z]{3}[ABCEFGHJLPT][A-Z][0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]");
  private static final Pattern TAN = Pattern.compile("[A-Z]{4}[0-9]{5}[A-Z]");
  private static final Pattern IEC = Pattern.compile("[A-Z0-9]{10}");
  private static final Pattern OTHER = Pattern.compile("[A-Z0-9/]{4,32}");

  private final byte[] lookupKey;
  private final byte[] encryptionKey;
  private final SecureRandom random = new SecureRandom();

  RegistrationIdentifiers(@Value("${taxos.identifiers.lookup-key:}") String lookup,
      @Value("${taxos.identifiers.encryption-key:}") String encryption, Environment env) {
    this.lookupKey = key(lookup, "TAXOS_IDENTIFIER_LOOKUP_KEY", "SYNTHETIC-DEV-ONLY-IDENTIFIER-LOOKUP", env);
    this.encryptionKey = key(encryption, "TAXOS_IDENTIFIER_ENCRYPTION_KEY", "SYNTHETIC-DEV-ONLY-IDENTIFIER-ENC", env);
    if (Arrays.equals(lookupKey, encryptionKey))
      throw new IllegalStateException("Identifier lookup and encryption keys must differ");
  }

  static byte[] key(String configured, String envName, String devSeed, Environment env) {
    if (configured != null && !configured.isBlank()) {
      byte[] k = Base64.getDecoder().decode(configured.trim());
      if (k.length != 32) throw new IllegalStateException(envName + " must be 32 bytes (base64)");
      return k;
    }
    var profiles = Arrays.asList(env.getActiveProfiles());
    if (!profiles.contains("dev") && !profiles.contains("test"))
      throw new IllegalStateException(envName + " is required outside dev/test");
    return sha256(devSeed);
  }

  /** Canonical form: upper case with spaces, hyphens and dots removed. */
  public static String normalize(String raw) {
    return raw == null ? "" : raw.replaceAll("[\\s.\\-]", "").toUpperCase(Locale.ROOT);
  }

  /** Returns null when valid, otherwise an error code. */
  public static String validate(String regType, String normalized) {
    boolean ok = switch (regType) {
      case "PAN" -> PAN.matcher(normalized).matches();
      case "GSTIN" -> GSTIN.matcher(normalized).matches() && gstinCheckDigitValid(normalized);
      case "TAN" -> TAN.matcher(normalized).matches();
      case "IEC" -> IEC.matcher(normalized).matches();
      default -> OTHER.matcher(normalized).matches();
    };
    return ok ? null : "identifier_format_invalid";
  }

  /** GSTIN check character (15th) per the published mod-36 scheme. */
  public static boolean gstinCheckDigitValid(String g) {
    if (g.length() != 15) return false;
    int sum = 0;
    for (int i = 0; i < 14; i++) {
      int v = ALNUM.indexOf(g.charAt(i));
      if (v < 0) return false;
      int p = v * ((i % 2) + 1);
      sum += p / 36 + p % 36;
    }
    return ALNUM.charAt((36 - (sum % 36)) % 36) == g.charAt(14);
  }

  public String lookup(String regType, String normalized) {
    try {
      Mac mac = Mac.getInstance("HmacSHA256");
      mac.init(new SecretKeySpec(lookupKey, "HmacSHA256"));
      return HexFormat.of().formatHex(mac.doFinal((regType + ":" + normalized).getBytes(StandardCharsets.UTF_8)));
    } catch (Exception e) { throw new IllegalStateException("lookup hashing failed", e); }
  }

  public String encrypt(String regType, String normalized) {
    try {
      byte[] iv = new byte[12]; random.nextBytes(iv);
      Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
      c.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(encryptionKey, "AES"), new GCMParameterSpec(128, iv));
      c.updateAAD(("registration:" + regType).getBytes(StandardCharsets.UTF_8));
      byte[] ct = c.doFinal(normalized.getBytes(StandardCharsets.UTF_8));
      byte[] out = new byte[iv.length + ct.length];
      System.arraycopy(iv, 0, out, 0, iv.length); System.arraycopy(ct, 0, out, iv.length, ct.length);
      return Base64.getEncoder().encodeToString(out);
    } catch (Exception e) { throw new IllegalStateException("identifier encryption failed", e); }
  }

  /** For authorised workflows only; never returned by list endpoints. */
  public String decrypt(String regType, String stored) {
    try {
      byte[] in = Base64.getDecoder().decode(stored);
      Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
      c.init(Cipher.DECRYPT_MODE, new SecretKeySpec(encryptionKey, "AES"), new GCMParameterSpec(128, in, 0, 12));
      c.updateAAD(("registration:" + regType).getBytes(StandardCharsets.UTF_8));
      return new String(c.doFinal(in, 12, in.length - 12), StandardCharsets.UTF_8);
    } catch (Exception e) { throw new IllegalStateException("identifier decryption failed", e); }
  }

  static byte[] sha256(String s) {
    try { return MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)); }
    catch (Exception e) { throw new IllegalStateException(e); }
  }
}
