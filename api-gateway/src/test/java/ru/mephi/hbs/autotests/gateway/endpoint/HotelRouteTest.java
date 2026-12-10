package ru.mephi.hbs.autotests.gateway.endpoint;

import com.jayway.jsonpath.JsonPath;
import org.jspecify.annotations.NonNull;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;
import ru.mephi.hbs.autotests.hotel.config.HotelTestConfiguration;
import ru.mephi.hbs.autotests.hotel.security.HotelTestJwt;

import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.NONE;

@SpringBootTest(classes = HotelTestConfiguration.class, webEnvironment = NONE)
class HotelRouteTest {

    private static final String HOTELS_REQUEST = "/api/hotels?page=0&size=1";
    private static final String STATISTICS_REQUEST = "/api/rooms/statistics?page=0&size=1";

    private final RestClient hotelClient;
    private final RestClient gatewayClient;
    private final HotelTestJwt hotelJwt;

    @Autowired
    HotelRouteTest(
            @NonNull RestClient hotelClient,
            HotelTestJwt hotelJwt,
            @Value("${HBS_GATEWAY_URL:http://127.0.0.1:18080}") String gatewayUrl
    ) {
        this.hotelClient = hotelClient;
        this.gatewayClient = hotelClient.mutate().baseUrl(gatewayUrl).build();
        this.hotelJwt = hotelJwt;
    }

    @ParameterizedTest
    @CsvSource({HOTELS_REQUEST + ", USER", STATISTICS_REQUEST + ", ADMIN"})
    void routesAuthenticatedHotelRequestThroughGateway(String path, String role) {
        // Arrange
        var token = hotelJwt.forRole(role);
        var directBody = hotelClient.get()
                .uri(path)
                .headers(headers -> headers.setBearerAuth(token))
                .retrieve()
                .body(String.class);
        var expected = JsonPath.<Map<String, Object>>read(directBody, "$");

        // Act
        var response = await().atMost(Duration.ofSeconds(60)).pollInterval(Duration.ofSeconds(1))
                .ignoreException(HttpServerErrorException.ServiceUnavailable.class)
                .until(() -> gatewayClient.get()
                        .uri(path)
                        .headers(headers -> headers.setBearerAuth(token))
                        .retrieve()
                        .toEntity(String.class), obj -> true);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(JsonPath.<Map<String, Object>>read(response.getBody(), "$")).isEqualTo(expected);
    }

}
