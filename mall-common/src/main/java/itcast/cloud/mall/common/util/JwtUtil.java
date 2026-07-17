package itcast.cloud.mall.common.util;

import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

@Component
public class JwtUtil {

    // 从配置文件读取密钥和过期时间
    @Value("${jwt.secret-key:MDk4ZjZiY2Q0NjIxZDM3M2NhZGU0ZTgzMjYyN2I0ZjY")
    private String secretKey;
    @Value("${jwt.expire-time:1800000}") // 默认30分钟，单位毫秒
    private Long expireTime;

    /**
     * 生成签名密钥
     */
    private SecretKey getSignKey() {
        // 注意：HS256算法要求密钥长度至少32个字符
        byte[] keyBytes = secretKey.getBytes(StandardCharsets.UTF_8);
        return Keys.hmacShaKeyFor(keyBytes);
    }

    /**
     * 生成JWT Token
     * @param userId 用户ID（作为Subject）
     * @param claims 自定义载荷数据（如username、role等）
     * @return JWT Token字符串
     */
    public String createToken(Long userId, Map<String, Object> claims) {
        long now = System.currentTimeMillis();
        // 签发时间
        Date issuedAt = new Date(now);
        // 过期时间
        Date expiration = new Date(now + expireTime);

        return Jwts.builder()
                .setClaims(claims)        // 自定义载荷
                .setSubject(String.valueOf(userId)) // 主题（一般放用户ID）
                .setIssuedAt(issuedAt)     // 签发时间
                .setExpiration(expiration) // 过期时间
                .signWith(getSignKey(), SignatureAlgorithm.HS256) // 签名算法和密钥
                .compact();
    }

    /**
     * 简化版生成Token（不带额外claims）
     */
    public String createToken(Long userId) {
        return createToken(userId, new HashMap<>());
    }

    /**
     * 解析Token，获取所有Claims
     */
    public Claims parseToken(String token) {
        return Jwts.parserBuilder()
                .setSigningKey(getSignKey())
                .build()
                .parseClaimsJws(token)
                .getBody();
    }

    /**
     * 从Token中获取用户ID
     */
    public Long getUserId(String token) {
        Claims claims = parseToken(token);
        return Long.valueOf(claims.getSubject());
    }

    /**
     * 验证Token是否有效（未过期、签名正确）
     */
    public boolean validateToken(String token) {
        try {
            parseToken(token);
            return true;
        } catch (ExpiredJwtException e) {
            System.err.println("Token已过期");
        } catch (SignatureException e) {
            System.err.println("Token签名无效");
        } catch (MalformedJwtException e) {
            System.err.println("Token格式错误");
        } catch (IllegalArgumentException e) {
            System.err.println("Token为空");
        }
        return false;
    }
}