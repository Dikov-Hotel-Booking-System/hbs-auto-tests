package ru.mephi.hbs.autotests.hotel.security;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;

import java.time.Instant;
import java.util.List;

public final class HotelTestJwt {

    private final JwtEncoder encoder;

    public HotelTestJwt(JwtEncoder encoder) {
        this.encoder = encoder;
    }

    public @NonNull String forRole(String role) {
        return forUser("10001", role);
    }

    public @NonNull String forUser(@Nullable String subject, String role) {
        var now = Instant.now();
        var claimsBuilder = JwtClaimsSet.builder()
                .issuer("hbs-booking-service")
                .audience(List.of("hbs-api"))
                .issuedAt(now)
                .expiresAt(now.plusSeconds(300))
                .claim("role", role);

        if (subject != null) {
            claimsBuilder.subject(subject);
        }

        return encoder.encode(JwtEncoderParameters.from(claimsBuilder.build())).getTokenValue();
    }
}
