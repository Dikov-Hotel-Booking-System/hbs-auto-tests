package ru.mephi.hbs.autotests.hotel.endpoint;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;
import ru.mephi.hbs.autotests.hotel.config.HotelTestConfiguration;
import ru.mephi.hbs.autotests.hotel.security.HotelTestJwt;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.NONE;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.FORBIDDEN;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.NO_CONTENT;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;
import static org.springframework.http.MediaType.APPLICATION_JSON;

@SpringBootTest(classes = HotelTestConfiguration.class, webEnvironment = NONE)
class DeleteRoomTest {

    private static final String HOTELS = "/api/hotels";
    private static final String ROOMS = "/api/rooms";
    private static final String DELETE_ROOM = ROOMS + "?id={id}";
    private static final String ADMIN = "ADMIN";
    private static final String USER = "USER";
    private static final long MISSING_ROOM_ID = Long.MAX_VALUE;
    private static final long ROOM_WITH_RELEASED_RESERVATION_ID = 201L;
    private static final long ROOM_WITH_ACTIVE_RESERVATION_ID = 202L;
    private static final int ROOM_NOT_FOUND_CODE = 1009;
    private static final int ROOM_HAS_RESERVATIONS_CODE = 1010;
    private static final int VALIDATION_ERROR_CODE = 9001;

    private final RestClient gatewayClient;
    private final HotelTestJwt testJwt;

    @Autowired
    DeleteRoomTest(
            RestClient hotelClient,
            HotelTestJwt testJwt,
            @Value("${HBS_GATEWAY_URL:http://127.0.0.1:18080}") String gatewayUrl
    ) {
        this.gatewayClient = hotelClient.mutate().baseUrl(gatewayUrl).build();
        this.testJwt = testJwt;
    }

    @Test
    void adminDeletesRoomWithoutReservationsThroughGateway() {
        // Arrange
        var token = testJwt.forRole(ADMIN);
        var roomId = createRoom(token);

        // Act
        var response = send(gatewayClient.delete().uri(DELETE_ROOM, roomId), token);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(NO_CONTENT);
        assertThat(response.getBody()).isNull();
        var repeated = send(gatewayClient.delete().uri(DELETE_ROOM, roomId), token);
        assertThat(repeated.getStatusCode()).isEqualTo(NOT_FOUND);
    }

    @ParameterizedTest
    @ValueSource(longs = {ROOM_WITH_ACTIVE_RESERVATION_ID, ROOM_WITH_RELEASED_RESERVATION_ID})
    void refusesToDeleteRoomWithReservations(long roomId) {
        // Arrange
        var token = testJwt.forRole(ADMIN);

        // Act
        var response = send(gatewayClient.delete().uri(DELETE_ROOM, roomId), token);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(CONFLICT);
        assertThat(JsonPath.parse(response.getBody()).<Integer>read("$.error_code"))
                .isEqualTo(ROOM_HAS_RESERVATIONS_CODE);
    }

    @Test
    void reportsMissingRoom() {
        // Arrange
        var token = testJwt.forRole(ADMIN);

        // Act
        var response = send(gatewayClient.delete().uri(DELETE_ROOM, MISSING_ROOM_ID), token);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(NOT_FOUND);
        assertThat(JsonPath.parse(response.getBody()).<Integer>read("$.error_code")).isEqualTo(ROOM_NOT_FOUND_CODE);
    }

    @ParameterizedTest
    @ValueSource(strings = {ROOMS, ROOMS + "?id=0", ROOMS + "?id=abc"})
    void rejectsMissingOrInvalidId(String path) {
        // Arrange
        var token = testJwt.forRole(ADMIN);

        // Act
        var response = send(gatewayClient.delete().uri(path), token);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(JsonPath.parse(response.getBody()).<Integer>read("$.error_code")).isEqualTo(VALIDATION_ERROR_CODE);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = USER)
    void requiresAuthenticationAndAdminRole(String role) {
        // Arrange
        String token = null;
        var expectedStatus = UNAUTHORIZED;
        if (role != null) {
            token = testJwt.forRole(role);
            expectedStatus = FORBIDDEN;
        }

        // Act
        var response = send(gatewayClient.delete().uri(DELETE_ROOM, MISSING_ROOM_ID), token);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(expectedStatus);
    }

    private long createRoom(String token) {
        var hotelBody = JsonPath.parse(Map.of("name", "name", "address", "address " + UUID.randomUUID())).jsonString();
        var hotel = gatewayClient.post()
                .uri(HOTELS)
                .contentType(APPLICATION_JSON)
                .body(hotelBody);
        var hotelResponse = send(hotel, token);
        assertThat(hotelResponse.getStatusCode()).isEqualTo(CREATED);
        var hotelId = JsonPath.parse(hotelResponse.getBody()).<Number>read("$.id").longValue();

        var roomBody = JsonPath.parse(Map.of("hotel_id", hotelId, "number", "number")).jsonString();
        var room = gatewayClient.post()
                .uri(ROOMS)
                .contentType(APPLICATION_JSON)
                .body(roomBody);
        var roomResponse = send(room, token);
        assertThat(roomResponse.getStatusCode()).isEqualTo(CREATED);
        return JsonPath.parse(roomResponse.getBody()).<Number>read("$.id").longValue();
    }

    private ResponseEntity<String> send(RestClient.RequestHeadersSpec<?> request, String token) {
        if (token != null) {
            request.headers(headers -> headers.setBearerAuth(token));
        }

        return await().atMost(Duration.ofSeconds(60))
                .pollInterval(Duration.ofSeconds(1))
                .ignoreException(HttpServerErrorException.ServiceUnavailable.class)
                .until(() -> request.retrieve()
                        .onStatus(HttpStatusCode::is4xxClientError, (httpRequest, response) -> {})
                        .toEntity(String.class), response -> true);
    }

}
