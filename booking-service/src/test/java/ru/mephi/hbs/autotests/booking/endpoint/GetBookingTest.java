package ru.mephi.hbs.autotests.booking.endpoint;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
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
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.NONE;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.FORBIDDEN;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.OK;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

@SpringBootTest(classes = BookingTestConfiguration.class, webEnvironment = NONE)
class GetBookingTest {

    private static final String GET_BOOKING = "/api/booking/{id}";
    private static final String USER = "USER";
    private static final String OWNER_ID = "10001";
    private static final int OWN_BOOKING_ID = 101;
    private static final int OTHER_BOOKING_ID = 103;
    private static final int MISSING_BOOKING_ID = 999;
    private static final int BOOKING_NOT_FOUND_CODE = 1002;
    private static final int VALIDATION_ERROR_CODE = 9001;

    private final RestClient bookingClient;
    private final HotelTestJwt testJwt;

    @Autowired
    GetBookingTest(@Qualifier("bookingClient") RestClient bookingClient, HotelTestJwt testJwt) {
        this.bookingClient = bookingClient;
        this.testJwt = testJwt;
    }

    @Test
    void returnsOwnBookingThroughGateway() {
        // Arrange
        var token = testJwt.forUser(OWNER_ID, USER);

        // Act
        var response = getBooking(OWN_BOOKING_ID, token);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(OK);
        var body = JsonPath.parse(response.getBody());
        assertThat(body.<Integer>read("$.id")).isEqualTo(OWN_BOOKING_ID);
        assertThat(body.<Integer>read("$.room_id")).isEqualTo(202);
        assertThat(body.<String>read("$.start_date")).isEqualTo("2026-12-05");
        assertThat(body.<String>read("$.end_date")).isEqualTo("2026-12-06");
        assertThat(body.<String>read("$.status")).isEqualTo("CONFIRMED");
    }

    @ParameterizedTest
    @ValueSource(ints = {OTHER_BOOKING_ID, MISSING_BOOKING_ID})
    void returnsSameErrorForAnotherUsersBookingAndMissingBooking(int bookingId) {
        // Arrange
        var token = testJwt.forUser(OWNER_ID, USER);

        // Act
        var response = getBooking(bookingId, token);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(NOT_FOUND);
        var body = JsonPath.parse(response.getBody());
        assertThat(body.<Integer>read("$.error_code")).isEqualTo(BOOKING_NOT_FOUND_CODE);
        assertThat(body.<String>read("$.message")).isEqualTo("бронирование не найдено");
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "id", "9223372036854775808"})
    void returnsFieldErrorForInvalidBookingId(String bookingId) {
        // Arrange
        var token = testJwt.forUser(OWNER_ID, USER);

        // Act
        var response = getBooking(bookingId, token);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(BAD_REQUEST);
        var body = JsonPath.parse(response.getBody());
        assertThat(body.<Integer>read("$.error_code")).isEqualTo(VALIDATION_ERROR_CODE);
        assertThat(body.<List<String>>read("$.field_errors[*].field")).containsExactly("id");
    }

    @Test
    void requiresAuthentication() {
        // Arrange
        String token = null;

        // Act
        var response = getBooking(OWN_BOOKING_ID, token);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(UNAUTHORIZED);
    }

    @Test
    void requiresUserRole() {
        // Arrange
        var token = testJwt.forUser(OWNER_ID, "ADMIN");

        // Act
        var response = getBooking(OWN_BOOKING_ID, token);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(FORBIDDEN);
    }

    private ResponseEntity<String> getBooking(Object bookingId, String token) {
        var request = bookingClient.get().uri(GET_BOOKING, bookingId);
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
