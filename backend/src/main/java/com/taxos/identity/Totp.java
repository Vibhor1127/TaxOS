package com.taxos.identity;
import javax.crypto.Mac; import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer; import java.security.SecureRandom; import java.util.*;
/** RFC 6238 TOTP (SHA-1, 30s, 6 digits) with Base32 secrets. */
public final class Totp {
  private static final String B32="ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
  private Totp(){}
  public static String newSecret(){
    byte[] b=new byte[20]; new SecureRandom().nextBytes(b); return encode(b);
  }
  static String encode(byte[] data){
    StringBuilder sb=new StringBuilder(); int buffer=0,bits=0;
    for(byte by:data){ buffer=(buffer<<8)|(by&0xff); bits+=8;
      while(bits>=5){ sb.append(B32.charAt((buffer>>(bits-5))&31)); bits-=5; } }
    if(bits>0) sb.append(B32.charAt((buffer<<(5-bits))&31));
    return sb.toString();
  }
  static byte[] decode(String s){
    s=s.replace("=","").toUpperCase(Locale.ROOT);
    java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream(); int buffer=0,bits=0;
    for(char c:s.toCharArray()){ int v=B32.indexOf(c); if(v<0) throw new IllegalArgumentException("Bad base32");
      buffer=(buffer<<5)|v; bits+=5; if(bits>=8){ out.write((buffer>>(bits-8))&0xff); bits-=8; } }
    return out.toByteArray();
  }
  public static String codeAt(String secret,long epochSeconds){
    try{
      long counter=epochSeconds/30;
      Mac mac=Mac.getInstance("HmacSHA1"); mac.init(new SecretKeySpec(decode(secret),"HmacSHA1"));
      byte[] hash=mac.doFinal(ByteBuffer.allocate(8).putLong(counter).array());
      int offset=hash[hash.length-1]&0x0f;
      int binary=((hash[offset]&0x7f)<<24)|((hash[offset+1]&0xff)<<16)|((hash[offset+2]&0xff)<<8)|(hash[offset+3]&0xff);
      return String.format("%06d",binary%1_000_000);
    }catch(Exception e){ throw new IllegalStateException("TOTP failure",e); }
  }
  /** Returns matched counter, or -1. Caller enforces replay (counter > last used). */
  public static long verifyCounter(String secret,String code){ return verifyCounter(secret,code,System.currentTimeMillis()/1000); }
  public static long verifyCounter(String secret,String code,long nowSeconds){
    if(code==null||!code.matches("\\d{6}")) return -1;
    long now=nowSeconds;
    for(long drift=-30;drift<=30;drift+=30){
      long counter=(now+drift)/30;
      if(java.security.MessageDigest.isEqual(codeAt(secret,now+drift).getBytes(),code.getBytes())) return counter;
    }
    return -1;
  }
  public static boolean verify(String secret,String code){
    if(code==null||!code.matches("\\d{6}")) return false;
    long now=System.currentTimeMillis()/1000;
    for(long drift=-30;drift<=30;drift+=30)
      if(java.security.MessageDigest.isEqual(codeAt(secret,now+drift).getBytes(),code.getBytes())) return true;
    return false;
  }
}
