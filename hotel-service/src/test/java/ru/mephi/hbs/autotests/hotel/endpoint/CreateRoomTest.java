package ru.mephi.hbs.autotests.hotel.endpoint;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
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
import java.util.List;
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
import static org.springframework.http.HttpStatus.UNAUTHORIZED;
import static org.springframework.http.MediaType.APPLICATION_JSON;

@SpringBootTest(classes = HotelTestConfiguration.class, webEnvironment = NONE)
class CreateRoomTest {

    private static final String HOTELS = "/api/hotels";
    private static final String ROOMS = "/api/rooms";
    private static final String ADMIN = "ADMIN";
    private static final String USER = "USER";
    private static final String NUMBER = "number";
    private static final long MISSING_HOTEL_ID = Long.MAX_VALUE;
    private static final int HOTEL_NOT_FOUND_CODE = 1003;
    private static final int DUPLICATE_ROOM_NUMBER_CODE = 1004;
    private static final int VALIDATION_ERROR_CODE = 9001;

    private final RestClient hotelClient;
    private final RestClient gatewayClient;
    private final HotelTestJwt testJwt;

    @Autowired
    CreateRoomTest(
            RestClient hotelClient,
            HotelTestJwt testJwt,
            @Value("${HBS_GATEWAY_URL:http://127.0.0.1:18080}") String gatewayUrl
    ) {
        this.hotelClient = hotelClient;
        this.gatewayClient = hotelClient.mutate().baseUrl(gatewayUrl).build();
        this.testJwt = testJwt;
    }

    @Test
    void createsRoomThroughGateway() {
        // Arrange
        var token = testJwt.forRole(ADMIN);
        var hotelId = createHotel(token);
        var body = createRoomBody(hotelId, NUMBER);

        // Act
        var response = createRoom(token, body);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(CREATED);
        var room = JsonPath.parse(response.getBody());
        assertThat(room.<Number>read("$.id").longValue()).isPositive();
        assertThat(room.<Number>read("$.hotel_id").longValue()).isEqualTo(hotelId);
        assertThat(room.<String>read("$.number")).isEqualTo(NUMBER);
    }

    @Test
    void rejectsDuplicateNumberInSameHotel() {
        // Arrange
        var token = testJwt.forRole(ADMIN);
        var hotelId = createHotel(token);
        var body = createRoomBody(hotelId, NUMBER);
        assertThat(createRoom(token, body).getStatusCode()).isEqualTo(CREATED);

        // Act
        var response = createRoom(token, body);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(CONFLICT);
        var error = JsonPath.parse(response.getBody());
        assertThat(error.<Integer>read("$.error_code")).isEqualTo(DUPLICATE_ROOM_NUMBER_CODE);
    }

    @Test
    void allowsSameNumberInAnotherHotel() {
        // Arrange
        var token = testJwt.forRole(ADMIN);
        var firstHotelId = createHotel(token);
        var secondHotelId = createHotel(token);
        assertThat(createRoom(token, createRoomBody(firstHotelId, NUMBER)).getStatusCode()).isEqualTo(CREATED);

        // Act
        var response = createRoom(token, createRoomBody(secondHotelId, NUMBER));

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(CREATED);
        var room = JsonPath.parse(response.getBody());
        assertThat(room.<Number>read("$.hotel_id").longValue()).isEqualTo(secondHotelId);
    }

    @Test
    void returnsNotFoundForMissingHotel() {
        // Arrange
        var token = testJwt.forRole(ADMIN);
        var body = createRoomBody(MISSING_HOTEL_ID, NUMBER);

        // Act
        var response = createRoom(token, body);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(NOT_FOUND);
        var error = JsonPath.parse(response.getBody());
        assertThat(error.<Integer>read("$.error_code")).isEqualTo(HOTEL_NOT_FOUND_CODE);
    }

    @Test
    void returnsFieldErrorsForInvalidRequest() {
        // Arrange
        var token = testJwt.forRole(ADMIN);
        var body = createRoomBody(0L, " ");

        // Act
        var response = createRoom(token, body);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(BAD_REQUEST);
        var error = JsonPath.parse(response.getBody());
        assertThat(error.<Integer>read("$.error_code")).isEqualTo(VALIDATION_ERROR_CODE);
        assertThat(error.<List<String>>read("$.field_errors[*].field")).containsExactlyInAnyOrder("hotel_id", "number");
    }

    @Test
    void requiresAuthentication() {
        // Arrange
        String token = null;
        var body = createRoomBody(MISSING_HOTEL_ID, NUMBER);

        // Act
        var response = createRoom(token, body);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(UNAUTHORIZED);
    }

    @Test
    void requiresAdminRole() {
        // Arrange
        var token = testJwt.forRole(USER);
        var body = createRoomBody(MISSING_HOTEL_ID, NUMBER);

        // Act
        var response = createRoom(token, body);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(FORBIDDEN);
    }

    private long createHotel(String token) {
        var body = JsonPath.parse(Map.of("name", "name", "address", "address " + UUID.randomUUID())).jsonString();
        var response = hotelClient.post()
                .uri(HOTELS)
                .contentType(APPLICATION_JSON)
                .headers(headers -> headers.setBearerAuth(token))
                .body(body)
                .retrieve()
                .body(String.class);
        return JsonPath.<Number>read(response, "$.id").longValue();
    }

    private static String createRoomBody(long hotelId, String number) {
        return JsonPath.parse(Map.of("hotel_id", hotelId, "number", number)).jsonString();
    }

    private ResponseEntity<String> createRoom(String token, String body) {
        var request = gatewayClient.post().uri(ROOMS).contentType(APPLICATION_JSON).body(body);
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
