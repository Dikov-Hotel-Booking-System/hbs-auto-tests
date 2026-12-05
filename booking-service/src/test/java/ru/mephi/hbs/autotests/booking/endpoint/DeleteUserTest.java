package ru.mephi.hbs.autotests.booking.endpoint;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;
import ru.mephi.hbs.autotests.booking.config.BookingTestConfiguration;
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
import static org.springframework.http.HttpStatus.OK;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;
import static org.springframework.http.MediaType.APPLICATION_JSON;

@SpringBootTest(classes = BookingTestConfiguration.class, webEnvironment = NONE)
class DeleteUserTest {

    private static final String USER_PATH = "/api/user";
    private static final String DELETE_USER = USER_PATH + "?id={id}";
    private static final String GET_BOOKING = "/api/booking/{id}";
    private static final String ADMIN = "ADMIN";
    private static final String USER = "USER";
    private static final long MISSING_USER_ID = Long.MAX_VALUE;
    private static final long USER_WITH_BOOKINGS_ID = 10001L;
    private static final int BOOKING_ID = 101;
    private static final int USER_NOT_FOUND = 1006;
    private static final int USER_HAS_BOOKINGS = 1007;
    private static final int VALIDATION_ERROR = 9001;

    private final RestClient bookingClient;
    private final HotelTestJwt testJwt;

    @Autowired
    DeleteUserTest(@Qualifier("bookingClient") RestClient bookingClient, HotelTestJwt testJwt) {
        this.bookingClient = bookingClient;
        this.testJwt = testJwt;
    }

    @Test
    void adminDeletesUserWithoutBookings() {
        // Arrange
        var token = testJwt.forRole(ADMIN);
        var userId = createUser(token);

        // Act
        var response = send(bookingClient.delete().uri(DELETE_USER, userId), token);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(NO_CONTENT);
        assertThat(response.getBody()).isNull();
        var repeated = send(bookingClient.delete().uri(DELETE_USER, userId), token);
        assertThat(repeated.getStatusCode()).isEqualTo(NOT_FOUND);
    }

    @Test
    void rejectsDeletingUserWithBookingsAndKeepsBooking() {
        // Arrange
        var adminToken = testJwt.forRole(ADMIN);
        var ownerToken = testJwt.forUser(Long.toString(USER_WITH_BOOKINGS_ID), USER);

        // Act
        var response = send(bookingClient.delete().uri(DELETE_USER, USER_WITH_BOOKINGS_ID), adminToken);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(CONFLICT);
        assertThat(JsonPath.parse(response.getBody()).<Integer>read("$.error_code")).isEqualTo(USER_HAS_BOOKINGS);
        var booking = send(bookingClient.get().uri(GET_BOOKING, BOOKING_ID), ownerToken);
        assertThat(booking.getStatusCode()).isEqualTo(OK);
        assertThat(JsonPath.parse(booking.getBody()).<Integer>read("$.id")).isEqualTo(BOOKING_ID);
    }

    @Test
    void rejectsMissingUser() {
        // Arrange
        var token = testJwt.forRole(ADMIN);

        // Act
        var response = send(bookingClient.delete().uri(DELETE_USER, MISSING_USER_ID), token);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(NOT_FOUND);
        assertThat(JsonPath.parse(response.getBody()).<Integer>read("$.error_code")).isEqualTo(USER_NOT_FOUND);
    }

    @ParameterizedTest
    @ValueSource(strings = {USER_PATH, USER_PATH + "?id=0", USER_PATH + "?id=abc"})
    void rejectsMissingOrInvalidId(String path) {
        // Arrange
        var token = testJwt.forRole(ADMIN);

        // Act
        var response = send(bookingClient.delete().uri(path), token);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(BAD_REQUEST);
        assertThat(JsonPath.parse(response.getBody()).<Integer>read("$.error_code")).isEqualTo(VALIDATION_ERROR);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = USER)
    void requiresAuthenticationAndAdminRole(String role) {
        // Arrange
        var token = role == null ? null : testJwt.forRole(role);
        var expected = role == null ? UNAUTHORIZED : FORBIDDEN;

        // Act
        var response = send(bookingClient.delete().uri(DELETE_USER, MISSING_USER_ID), token);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(expected);
    }

    private long createUser(String token) {
        var body = JsonPath.parse(Map.of(
                "username", "username_" + UUID.randomUUID(),
                "password", "password",
                "role", USER
        )).jsonString();
        var request = bookingClient.post().uri(USER_PATH).contentType(APPLICATION_JSON).body(body);
        var response = send(request, token);
        assertThat(response.getStatusCode()).isEqualTo(CREATED);
        return JsonPath.parse(response.getBody()).<Number>read("$.id").longValue();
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
