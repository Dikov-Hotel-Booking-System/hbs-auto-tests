package ru.mephi.hbs.autotests.hotel;

import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;

import java.time.Instant;
import java.util.List;

public final class HotelTestJwt {

    private final JwtEncoder encoder;

    HotelTestJwt(JwtEncoder encoder) {
        this.encoder = encoder;
    }

    public String forRole(String role) {
        var now = Instant.now();
        var claims = JwtClaimsSet.builder()
                .issuer("hbs-booking-service")
                .subject("10001")
                .audience(List.of("hbs-api"))
                .issuedAt(now)
                .expiresAt(now.plusSeconds(300))
                .claim("role", role)
                .build();

        return encoder.encode(JwtEncoderParameters.from(claims)).getTokenValue();
    }
}
