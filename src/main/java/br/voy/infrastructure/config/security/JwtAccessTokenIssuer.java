package br.voy.infrastructure.config.security;

import br.voy.domain.ports.AccessTokenIssuer;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Component;

@Component
public class JwtAccessTokenIssuer implements AccessTokenIssuer {

    private final NimbusJwtEncoder encoder;
    private final Duration ttl;
    private final String issuer;
    private final String audience;

    public JwtAccessTokenIssuer(
            @Value("${voy.security.jwt.hmac-secret}") String hmacSecret,
            @Value("${voy.security.jwt.ttl:1h}") Duration ttl,
            @Value("${voy.security.jwt.issuer:voy-ms-registration}") String issuer,
            @Value("${voy.security.jwt.audience:voy-app}") String audience) {
        byte[] secret = hmacSecret.getBytes(StandardCharsets.UTF_8);
        this.encoder =
                new NimbusJwtEncoder(
                        new ImmutableSecret<>(new SecretKeySpec(secret, "HmacSHA256")));
        this.ttl = ttl;
        this.issuer = issuer;
        this.audience = audience;
    }

    @Override
    public String issue(Long userId) {
        Instant now = Instant.now();
        JwtClaimsSet claims =
                JwtClaimsSet.builder()
                        .issuer(issuer)
                        .audience(List.of(audience))
                        .issuedAt(now)
                        .expiresAt(now.plus(ttl))
                        .claim("userId", userId)
                        .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }
}
