package com.taxos.identity;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import javax.crypto.Cipher; import javax.crypto.spec.*;
import java.nio.charset.StandardCharsets; import java.security.*;
import java.util.*;
/** AES-GCM encryption of MFA secrets. Key from TAXOS_MFA_ENCRYPTION_KEY (Base64 32 bytes).
 *  A labelled synthetic dev key is used only outside the prod profile. */
@Component
public class SecretCrypto {
  private final byte[] key;
  SecretCrypto(@Value("${taxos.mfa.encryption-key:}") String configured, Environment env){
    if(configured!=null&&!configured.isBlank()) key=Base64.getDecoder().decode(configured);
    else if(Arrays.asList(env.getActiveProfiles()).contains("prod")
        || (!Arrays.asList(env.getActiveProfiles()).contains("dev")
        && !Arrays.asList(env.getActiveProfiles()).contains("test")))
      throw new IllegalStateException("TAXOS_MFA_ENCRYPTION_KEY is required outside dev/test");
    else key=sha256("SYNTHETIC-DEV-ONLY-TAXOS-MFA-KEY");
    if(key.length!=32) throw new IllegalStateException("MFA encryption key must be 32 bytes");
  }
  static byte[] sha256(String s){ try{return MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));}catch(Exception e){throw new IllegalStateException(e);} }
  public String encrypt(String plain){
    try{ byte[] iv=new byte[12]; new SecureRandom().nextBytes(iv);
      Cipher c=Cipher.getInstance("AES/GCM/NoPadding"); c.init(Cipher.ENCRYPT_MODE,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,iv));
      byte[] ct=c.doFinal(plain.getBytes(StandardCharsets.UTF_8));
      byte[] all=new byte[iv.length+ct.length]; System.arraycopy(iv,0,all,0,iv.length); System.arraycopy(ct,0,all,iv.length,ct.length);
      return Base64.getEncoder().encodeToString(all);
    }catch(Exception e){throw new IllegalStateException(e);}
  }
  public String decrypt(String encoded){
    try{ byte[] all=Base64.getDecoder().decode(encoded);
      Cipher c=Cipher.getInstance("AES/GCM/NoPadding");
      c.init(Cipher.DECRYPT_MODE,new SecretKeySpec(key,"AES"),new GCMParameterSpec(128,Arrays.copyOfRange(all,0,12)));
      return new String(c.doFinal(Arrays.copyOfRange(all,12,all.length)),StandardCharsets.UTF_8);
    }catch(Exception e){throw new IllegalStateException(e);}
  }
  public static String hashToken(String token){
    return HexFormat.of().formatHex(sha256(token));
  }
}
