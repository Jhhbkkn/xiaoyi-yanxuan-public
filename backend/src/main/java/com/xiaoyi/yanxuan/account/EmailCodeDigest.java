package com.xiaoyi.yanxuan.account;

import com.xiaoyi.yanxuan.config.JwtProperties;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/** A server-side secret prevents offline enumeration of the six-digit code space. */
@Component
public class EmailCodeDigest {
    private final byte[] key;
    public EmailCodeDigest(JwtProperties properties) {
        key=properties.secret().getBytes(StandardCharsets.UTF_8);
    }
    public String hash(long user,String purpose,String email,int version,String challenge,String code) {
        try {
            Mac mac=Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key,"HmacSHA256"));
            String message=String.join("\u0000","xiaoyi-email-code-v1",Long.toString(user),purpose,email,
                    Integer.toString(version),challenge,code);
            return HexFormat.of().formatHex(mac.doFinal(message.getBytes(StandardCharsets.UTF_8)));
        } catch(java.security.GeneralSecurityException error) {throw new IllegalStateException("验证码摘要暂不可用",error);}
    }
    public boolean matches(String actual,long user,String purpose,String email,int version,String challenge,String code) {
        return MessageDigest.isEqual(actual.getBytes(StandardCharsets.US_ASCII),
                hash(user,purpose,email,version,challenge,code).getBytes(StandardCharsets.US_ASCII));
    }
}
