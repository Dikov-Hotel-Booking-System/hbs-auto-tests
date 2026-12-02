package ru.mephi.hbs.autotests.booking.endpoint;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.NONE;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.FORBIDDEN;
import static org.springframework.http.HttpStatus.OK;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;

@SpringBootTest(classes = BookingTestConfiguration.class, webEnvironment = NONE)
class GetBookingsTest {

    private static final String GET_BOOKINGS = "/api/bookings";
    private static final String USER = "USER";
    private static final String OWNER_ID = "10001";
    private static final String OTHER_USER_ID = "10002";
    private static final String USER_WITHOUT_BOOKINGS_ID = "10003";
    private static final int DEFAULT_PAGE = 0;
    private static final int DEFAULT_SIZE = 20;
    private static final int OWNER_BOOKINGS = 3;
    private static final int VALIDATION_ERROR_CODE = 9001;

    private final RestClient bookingClient;
    private final HotelTestJwt testJwt;

    @Autowired
    GetBookingsTest(@Qualifier("bookingClient") RestClient bookingClient, HotelTestJwt testJwt) {
        this.bookingClient = bookingClient;
        this.testJwt = testJwt;
    }

    @Test
    void returnsOnlyOwnBookingsInOrderFromNewestToOldest() {
        // Arrange
        var token = testJwt.forUser(OWNER_ID, USER);

        // Act
        var response = getBookings(GET_BOOKINGS + "?userId={userId}", token, OTHER_USER_ID);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(OK);
        var body = JsonPath.parse(response.getBody());
        assertThat(body.<Integer>read("$.page")).isEqualTo(DEFAULT_PAGE);
        assertThat(body.<Integer>read("$.size")).isEqualTo(DEFAULT_SIZE);
        assertThat(body.<Integer>read("$.total_elements")).isEqualTo(OWNER_BOOKINGS);
        assertThat(body.<Integer>read("$.total_pages")).isEqualTo(1);
        assertThat(body.<List<Integer>>read("$.bookings[*].id")).containsExactly(101, 102, 100);
        assertThat(body.<Integer>read("$.bookings[0].room_id")).isEqualTo(202);
        assertThat(body.<String>read("$.bookings[0].start_date")).isEqualTo("2026-12-05");
        assertThat(body.<String>read("$.bookings[0].end_date")).isEqualTo("2026-12-06");
        assertThat(body.<String>read("$.bookings[0].status")).isEqualTo("CONFIRMED");
    }

    @Test
    void returnsRequestedPageAndOwnerTotals() {
        // Arrange
        var token = testJwt.forUser(OWNER_ID, USER);
        var page = 1;
        var size = 2;

        // Act
        var response = getBookings(GET_BOOKINGS + "?page={page}&size={size}", token, page, size);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(OK);
        var body = JsonPath.parse(response.getBody());
        assertThat(body.<Integer>read("$.page")).isEqualTo(page);
        assertThat(body.<Integer>read("$.size")).isEqualTo(size);
        assertThat(body.<Integer>read("$.total_elements")).isEqualTo(OWNER_BOOKINGS);
        assertThat(body.<Integer>read("$.total_pages")).isEqualTo(2);
        assertThat(body.<List<Integer>>read("$.bookings[*].id")).containsExactly(100);
    }

    @Test
    void returnsEmptyHistoryForUserWithoutBookings() {
        // Arrange
        var token = testJwt.forUser(USER_WITHOUT_BOOKINGS_ID, USER);

        // Act
        var response = getBookings(GET_BOOKINGS, token);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(OK);
        var body = JsonPath.parse(response.getBody());
        assertThat(body.<List<?>>read("$.bookings")).isEmpty();
        assertThat(body.<Integer>read("$.total_elements")).isZero();
        assertThat(body.<Integer>read("$.total_pages")).isZero();
    }

    @ParameterizedTest
    @CsvSource({
            "?page=-1, page",
            "?size=0, size",
            "?size=101, size",
            "?page=page, page"
    })
    void returnsFieldErrorForInvalidPagination(String query, String field) {
        // Arrange
        var token = testJwt.forUser(OWNER_ID, USER);

        // Act
        var response = getBookings(GET_BOOKINGS + query, token);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(BAD_REQUEST);
        var body = JsonPath.parse(response.getBody());
        assertThat(body.<Integer>read("$.error_code")).isEqualTo(VALIDATION_ERROR_CODE);
        assertThat(body.<String>read("$.message")).isEqualTo("ошибка валидации запроса");
        assertThat(body.<List<?>>read("$.field_errors")).hasSize(1);
        assertThat(body.<String>read("$.field_errors[0].field")).isEqualTo(field);
        assertThat(body.<String>read("$.field_errors[0].message")).isNotBlank();
    }

    @Test
    void requiresAuthentication() {
        // Arrange
        String token = null;

        // Act
        var response = getBookings(GET_BOOKINGS, token);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(UNAUTHORIZED);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"subject", "0"})
    void rejectsTokensWithInvalidUserId(String subject) {
        // Arrange
        var token = testJwt.forUser(subject, USER);

        // Act
        var response = getBookings(GET_BOOKINGS, token);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(UNAUTHORIZED);
    }

    @Test
    void requiresUserRole() {
        // Arrange
        var token = testJwt.forUser(OWNER_ID, "ADMIN");

        // Act
        var response = getBookings(GET_BOOKINGS, token);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(FORBIDDEN);
    }

    private ResponseEntity<String> getBookings(String path, String token, Object... uriVariables) {
        var request = bookingClient.get().uri(path, uriVariables);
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
