package ru.mephi.hbs.autotests.booking.endpoint;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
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
import static org.springframework.http.HttpMethod.PATCH;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpStatus.BAD_REQUEST;
import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.CREATED;
import static org.springframework.http.HttpStatus.FORBIDDEN;
import static org.springframework.http.HttpStatus.NOT_FOUND;
import static org.springframework.http.HttpStatus.OK;
import static org.springframework.http.HttpStatus.UNAUTHORIZED;
import static org.springframework.http.MediaType.APPLICATION_JSON;

@SpringBootTest(classes = BookingTestConfiguration.class, webEnvironment = NONE)
class UpdateUserTest {

    private static final String USER_PATH = "/api/user";
    private static final String ADMIN = "ADMIN";
    private static final String USER = "USER";
    private static final String PASSWORD = "password";
    private static final long MISSING_USER_ID = Long.MAX_VALUE;
    private static final int DUPLICATE_USERNAME = 1005;
    private static final int USER_NOT_FOUND = 1006;
    private static final int VALIDATION_ERROR = 9001;

    private final RestClient bookingClient;
    private final HotelTestJwt testJwt;

    @Autowired
    UpdateUserTest(@Qualifier("bookingClient") RestClient bookingClient, HotelTestJwt testJwt) {
        this.bookingClient = bookingClient;
        this.testJwt = testJwt;
    }

    @Test
    void adminUpdatesUsernameAndRoleThroughGateway() {
        // Arrange
        var token = testJwt.forRole(ADMIN);
        var userId = createUser(token, newUsername());
        var username = newUsername();

        // Act
        var response = send(PATCH, token, Map.of("id", userId, "username", username, "role", ADMIN));

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(OK);
        var user = JsonPath.<Map<String, Object>>read(response.getBody(), "$");
        assertThat(user).containsOnlyKeys("id", "username", "role")
                .containsEntry("username", username)
                .containsEntry("role", ADMIN);
        assertThat(((Number) user.get("id")).longValue()).isEqualTo(userId);
    }

    @Test
    void changingPasswordPreservesUsernameAndRole() {
        // Arrange
        var token = testJwt.forRole(ADMIN);
        var username = newUsername();
        var userId = createUser(token, username);

        // Act
        var response = send(PATCH, token, Map.of("id", userId, "password", "new_password"));

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(OK);
        var user = JsonPath.<Map<String, Object>>read(response.getBody(), "$");
        assertThat(user).containsOnlyKeys("id", "username", "role")
                .containsEntry("username", username)
                .containsEntry("role", USER);
        assertThat(((Number) user.get("id")).longValue()).isEqualTo(userId);
    }

    @Test
    void rejectsExistingUsername() {
        // Arrange
        var token = testJwt.forRole(ADMIN);
        var userId = createUser(token, newUsername());
        var username = newUsername();
        createUser(token, username);

        // Act
        var response = send(PATCH, token, Map.of("id", userId, "username", username));

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(CONFLICT);
        assertThat(JsonPath.parse(response.getBody()).<Integer>read("$.error_code")).isEqualTo(DUPLICATE_USERNAME);
    }

    @Test
    void rejectsMissingUser() {
        // Arrange
        var token = testJwt.forRole(ADMIN);
        var body = Map.of("id", MISSING_USER_ID, "role", USER);

        // Act
        var response = send(PATCH, token, body);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(NOT_FOUND);
        assertThat(JsonPath.parse(response.getBody()).<Integer>read("$.error_code")).isEqualTo(USER_NOT_FOUND);
    }

    @Test
    void rejectsEmptyUpdate() {
        // Arrange
        var token = testJwt.forRole(ADMIN);
        var body = Map.of("id", MISSING_USER_ID);

        // Act
        var response = send(PATCH, token, body);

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
        var body = Map.of("id", MISSING_USER_ID, "role", ADMIN);
        var expectedStatus = role == null ? UNAUTHORIZED : FORBIDDEN;

        // Act
        var response = send(PATCH, token, body);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(expectedStatus);
    }

    private long createUser(String token, String username) {
        var response = send(POST, token, Map.of("username", username, "password", PASSWORD, "role", USER));
        assertThat(response.getStatusCode()).isEqualTo(CREATED);
        return JsonPath.parse(response.getBody()).<Number>read("$.id").longValue();
    }

    private static String newUsername() {
        return "username_" + UUID.randomUUID();
    }

    private ResponseEntity<String> send(HttpMethod method, String token, Map<String, ?> body) {
        var request = bookingClient.method(method)
                .uri(USER_PATH)
                .contentType(APPLICATION_JSON)
                .body(JsonPath.parse(body).jsonString());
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
