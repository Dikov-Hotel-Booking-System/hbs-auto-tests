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
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.NONE;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.FORBIDDEN;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;
import static org.springframework.http.MediaType.APPLICATION_JSON;

@SpringBootTest(classes = BookingTestConfiguration.class, webEnvironment = NONE)
class CreateUserTest {

    private static final String CREATE_USER = "/api/user";
    private static final String ADMIN = "ADMIN";
    private static final String USER = "USER";
    private static final String USERNAME = "username";
    private static final String PASSWORD = "password";
    private static final int DUPLICATE_USERNAME_CODE = 1005;
    private static final int VALIDATION_ERROR_CODE = 9001;

    private final RestClient bookingClient;
    private final HotelTestJwt testJwt;

    @Autowired
    CreateUserTest(@Qualifier("bookingClient") RestClient bookingClient, HotelTestJwt testJwt) {
        this.bookingClient = bookingClient;
        this.testJwt = testJwt;
    }

    @ParameterizedTest
    @ValueSource(strings = {USER, ADMIN})
    void adminCreatesUserWithRequestedRoleThroughGateway(String role) {
        // Arrange
        var token = testJwt.forRole(ADMIN);
        var username = USERNAME + "_" + UUID.randomUUID();
        var body = createUserBody(username, PASSWORD, role);

        // Act
        var response = createUser(token, body);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(CREATED);
        var user = JsonPath.<Map<String, Object>>read(response.getBody(), "$");
        assertThat(user).containsOnlyKeys("id", "username", "role");
        assertThat(((Number) user.get("id")).longValue()).isPositive();
        assertThat(user).containsEntry("username", username).containsEntry("role", role);
    }

    @Test
    void rejectsDuplicateUsername() {
        // Arrange
        var token = testJwt.forRole(ADMIN);
        var username = USERNAME + "_" + UUID.randomUUID();
        var body = createUserBody(username, PASSWORD, USER);
        assertThat(createUser(token, body).getStatusCode()).isEqualTo(CREATED);

        // Act
        var response = createUser(token, createUserBody(username, PASSWORD, ADMIN));

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(CONFLICT);
        var error = JsonPath.parse(response.getBody());
        assertThat(error.<Integer>read("$.error_code")).isEqualTo(DUPLICATE_USERNAME_CODE);
    }

    @Test
    void rejectsPasswordAboveUtf8ByteLimit() {
        // Arrange
        var token = testJwt.forRole(ADMIN);
        var body = createUserBody(USERNAME, "я".repeat(37), USER);

        // Act
        var response = createUser(token, body);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(BAD_REQUEST);
        var error = JsonPath.parse(response.getBody());
        assertThat(error.<Integer>read("$.error_code")).isEqualTo(VALIDATION_ERROR_CODE);
        assertThat(error.<List<String>>read("$.field_errors[*].field")).containsExactly("password");
    }

    @Test
    void rejectsNumericRole() {
        // Arrange
        var token = testJwt.forRole(ADMIN);
        var body = createUserBody(USERNAME, PASSWORD, 0);

        // Act
        var response = createUser(token, body);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(BAD_REQUEST);
        var error = JsonPath.parse(response.getBody());
        assertThat(error.<Integer>read("$.error_code")).isEqualTo(VALIDATION_ERROR_CODE);
    }

    @Test
    void requiresAuthentication() {
        // Arrange
        String token = null;
        var body = createUserBody(USERNAME, PASSWORD, USER);

        // Act
        var response = createUser(token, body);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(UNAUTHORIZED);
    }

    @Test
    void requiresAdminRole() {
        // Arrange
        var token = testJwt.forRole(USER);
        var body = createUserBody(USERNAME, PASSWORD, USER);

        // Act
        var response = createUser(token, body);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(FORBIDDEN);
    }

    private static String createUserBody(String username, String password, Object role) {
        return JsonPath.parse(Map.of("username", username, "password", password, "role", role)).jsonString();
    }

    private ResponseEntity<String> createUser(String token, String body) {
        var request = bookingClient.post().uri(CREATE_USER).contentType(APPLICATION_JSON).body(body);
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
