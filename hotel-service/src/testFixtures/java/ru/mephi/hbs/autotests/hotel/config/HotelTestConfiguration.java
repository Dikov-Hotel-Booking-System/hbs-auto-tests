package ru.mephi.hbs.autotests.hotel.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.security.converter.RsaKeyConverters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.web.client.RestClient;
import ru.mephi.hbs.autotests.hotel.security.HotelTestJwt;

import java.io.IOException;
import java.net.http.HttpClient;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

@SpringBootConfiguration(proxyBeanMethods = false)
public class HotelTestConfiguration {

    @Bean
    RestClient hotelClient(@Value("${HBS_HOTEL_URL:http://127.0.0.1:18083}") String baseUrl) {
        var httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
        var requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(10));

        return RestClient.builder()
                .baseUrl(baseUrl)
                .requestFactory(requestFactory)
                .build();
    }

    @Bean
    HotelTestJwt hotelJwt(@Value("${hbs.hotel.test-key-directory:../config/hotel}") String keyDirectory)
            throws IOException {
        var directory = Path.of(keyDirectory);
        try (var publicKeyFile = Files.newInputStream(directory.resolve("jwt-public.pem"));
             var privateKeyFile = Files.newInputStream(directory.resolve("jwt-private.pem"))) {
            var publicKey = RsaKeyConverters.x509().convert(publicKeyFile);
            var privateKey = RsaKeyConverters.pkcs8().convert(privateKeyFile);
            return new HotelTestJwt(NimbusJwtEncoder.withKeyPair(publicKey, privateKey).build());
        }
    }
}
