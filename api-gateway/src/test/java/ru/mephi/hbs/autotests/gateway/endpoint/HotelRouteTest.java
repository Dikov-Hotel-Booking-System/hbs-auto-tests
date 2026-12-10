package ru.mephi.hbs.autotests.gateway.endpoint;

import com.jayway.jsonpath.JsonPath;
import org.jspecify.annotations.NonNull;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;
import ru.mephi.hbs.autotests.hotel.config.HotelTestConfiguration;
import ru.mephi.hbs.autotests.hotel.security.HotelTestJwt;

import java.time.Duration;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.awaitility.Awaitility.await;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.NONE;

@SpringBootTest(classes = HotelTestConfiguration.class, webEnvironment = NONE)
class HotelRouteTest {

    private static final String HOTELS_REQUEST = "/api/hotels?page=0&size=1";
    private static final String STATISTICS_REQUEST = "/api/rooms/statistics?page=0&size=1";
    private static final String AVAILABLE_ROOMS_REQUEST = "/api/rooms?start_date=2026-12-05&end_date=2026-12-06&size=1";
    private static final String RECOMMENDED_ROOMS_REQUEST =
            "/api/rooms/recommend?start_date=2026-12-05&end_date=2026-12-06&size=1";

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
    @CsvSource({
            HOTELS_REQUEST + ", USER",
            STATISTICS_REQUEST + ", ADMIN",
            AVAILABLE_ROOMS_REQUEST + ", USER",
            RECOMMENDED_ROOMS_REQUEST + ", USER",
    })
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

    @ParameterizedTest
    @ValueSource(strings = {"/api/rooms/1/confirm-availability", "/api/rooms/1/release"})
    void rejectsInternalRoomRequestsAtGateway(String path) {
        // Arrange
        var token = hotelJwt.forRole("ADMIN");
        var request = gatewayClient.post()
                .uri(path)
                .headers(headers -> headers.setBearerAuth(token));

        // Act
        var error = catchThrowable(() -> request.retrieve().toBodilessEntity());

        // Assert
        assertThat(error).isInstanceOfSatisfying(HttpClientErrorException.NotFound.class, response ->
                assertThat(response.getResponseBodyAsString()).isEmpty()
        );
    }

}
