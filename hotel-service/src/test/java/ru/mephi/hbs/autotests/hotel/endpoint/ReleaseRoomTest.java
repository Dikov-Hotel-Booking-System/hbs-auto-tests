package ru.mephi.hbs.autotests.hotel.endpoint;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import ru.mephi.hbs.autotests.hotel.config.HotelTestConfiguration;
import ru.mephi.hbs.autotests.hotel.security.HotelTestJwt;

import java.util.List;
import java.util.Map;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.NONE;
import static org.springframework.http.HttpStatus.NO_CONTENT;
import static org.springframework.http.MediaType.APPLICATION_JSON;

@SpringBootTest(classes = HotelTestConfiguration.class, webEnvironment = NONE)
class ReleaseRoomTest {

    private static final String ROOMS = "/api/rooms";
    private static final String RELEASE_ROOM = ROOMS + "/{id}/release";
    private static final String BOOKING_SERVICE = "hbs-booking-service";
    private static final String START_DATE = "2026-12-21";
    private static final String END_DATE = "2026-12-22";
    private static final int RESERVED_ROOM_ID = 206;
    private static final int OTHER_ROOM_ID = 204;
    private static final long BOOKING_ID = 105L;
    private static final long UNCONFIRMED_BOOKING_ID = 106L;
    private static final int INVALID_STAY_DATES_CODE = 1012;

    private final RestClient hotelClient;
    private final RestClient gatewayClient;
    private final HotelTestJwt testJwt;
    private final String password;

    @Autowired
    ReleaseRoomTest(
            RestClient hotelClient,
            HotelTestJwt testJwt,
            @Value("${HBS_GATEWAY_URL:http://127.0.0.1:18080}") String gatewayUrl,
            @Value("${HBS_INTERSERVICE_PASSWORD}") String password
    ) {
        this.hotelClient = hotelClient;
        this.gatewayClient = hotelClient.mutate().baseUrl(gatewayUrl).build();
        this.testJwt = testJwt;
        this.password = password;
    }

    @Test
    void releasesOnlyTheMatchingReservationAndAcceptsRepeats() {
        // Arrange
        var body = releaseBody(BOOKING_ID, END_DATE);
        assertThat(availableRoomIds()).doesNotContain(RESERVED_ROOM_ID);

        // Act
        var mismatched = release(hotelClient, OTHER_ROOM_ID, body, password).retrieve().toBodilessEntity();
        assertThat(availableRoomIds()).doesNotContain(RESERVED_ROOM_ID);
        var released = release(hotelClient, RESERVED_ROOM_ID, body, password).retrieve().toBodilessEntity();
        var repeated = release(hotelClient, RESERVED_ROOM_ID, body, password).retrieve().toBodilessEntity();

        // Assert
        assertThat(mismatched.getStatusCode()).isEqualTo(NO_CONTENT);
        assertThat(released.getStatusCode()).isEqualTo(NO_CONTENT);
        assertThat(repeated.getStatusCode()).isEqualTo(NO_CONTENT);
        assertThat(availableRoomIds()).contains(RESERVED_ROOM_ID);
    }

    @Test
    void acceptsReleaseBeforeConfirmationAndKeepsTheRoomFree() {
        // Arrange
        var body = releaseBody(UNCONFIRMED_BOOKING_ID, END_DATE);

        // Act
        var released = release(hotelClient, OTHER_ROOM_ID, body, password).retrieve().toBodilessEntity();
        var repeated = release(hotelClient, OTHER_ROOM_ID, body, password).retrieve().toBodilessEntity();

        // Assert
        assertThat(released.getStatusCode()).isEqualTo(NO_CONTENT);
        assertThat(repeated.getStatusCode()).isEqualTo(NO_CONTENT);
        assertThat(availableRoomIds()).contains(OTHER_ROOM_ID);
    }

    @Test
    void rejectsInvalidServicePassword() {
        // Arrange
        var request = release(hotelClient, RESERVED_ROOM_ID, releaseBody(BOOKING_ID, END_DATE), password + "-wrong");

        // Act
        var error = catchThrowable(() -> request.retrieve().toBodilessEntity());

        // Assert
        assertThat(error).isInstanceOf(HttpClientErrorException.Unauthorized.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"USER", "ADMIN"})
    void rejectsUserJwt(String role) {
        // Arrange
        var request = hotelClient.post()
                .uri(RELEASE_ROOM, RESERVED_ROOM_ID)
                .headers(headers -> headers.setBearerAuth(testJwt.forRole(role)))
                .contentType(APPLICATION_JSON)
                .body(releaseBody(BOOKING_ID, END_DATE));

        // Act
        var error = catchThrowable(() -> request.retrieve().toBodilessEntity());

        // Assert
        assertThat(error).isInstanceOf(HttpClientErrorException.Unauthorized.class);
    }

    @Test
    void rejectsInvalidStayDates() {
        // Arrange
        var request = release(hotelClient, RESERVED_ROOM_ID, releaseBody(BOOKING_ID, START_DATE), password);

        // Act
        var error = catchThrowable(() -> request.retrieve().toBodilessEntity());

        // Assert
        assertThat(error).isInstanceOfSatisfying(HttpClientErrorException.BadRequest.class,
                response -> assertThat(JsonPath.<Integer>read(response.getResponseBodyAsString(), "$.error_code"))
                        .isEqualTo(INVALID_STAY_DATES_CODE));
    }

    @Test
    void gatewayRejectsTheServiceAccountToo() {
        // Arrange
        var request = release(gatewayClient, RESERVED_ROOM_ID, releaseBody(BOOKING_ID, END_DATE), password);

        // Act
        var error = catchThrowable(() -> request.retrieve().toBodilessEntity());

        // Assert
        assertThat(error).isInstanceOf(HttpClientErrorException.NotFound.class);
    }

    private RestClient.RequestHeadersSpec<?> release(
            RestClient client,
            int roomId,
            String body,
            String servicePassword
    ) {
        return client.post()
                .uri(RELEASE_ROOM, roomId)
                .headers(headers -> headers.setBasicAuth(BOOKING_SERVICE, servicePassword, UTF_8))
                .contentType(APPLICATION_JSON)
                .body(body);
    }

    private String releaseBody(long bookingId, String endDate) {
        return JsonPath.parse(Map.of("booking_id", bookingId, "start_date", START_DATE, "end_date", endDate))
                .jsonString();
    }

    private List<Integer> availableRoomIds() {
        var body = hotelClient.get()
                .uri(ROOMS + "?start_date={start}&end_date={end}&size=100", START_DATE, END_DATE)
                .headers(headers -> headers.setBearerAuth(testJwt.forRole("USER")))
                .retrieve()
                .body(String.class);
        return JsonPath.read(body, "$.rooms[*].id");
    }

}
