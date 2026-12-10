package ru.mephi.hbs.autotests.hotel.endpoint;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import ru.mephi.hbs.autotests.hotel.config.HotelTestConfiguration;
import ru.mephi.hbs.autotests.hotel.security.HotelTestJwt;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.NONE;
import static org.springframework.http.HttpStatus.OK;

@SpringBootTest(classes = HotelTestConfiguration.class, webEnvironment = NONE)
class GetRecommendedRoomsTest {

    private static final String RECOMMEND = "/api/rooms/recommend";
    private static final String STAY = "?start_date=2026-12-05&end_date=2026-12-06";
    private static final String USER = "USER";
    private static final int UNAVAILABLE_ROOM = 201;
    private static final int BOOKED_ROOM = 202;
    private static final int ROOM_WITH_ONE_BOOKING = 203;
    private static final int FIRST_ROOM_WITH_ZERO_BOOKINGS = 204;
    private static final int SECOND_ROOM_WITH_ZERO_BOOKINGS = 205;
    private static final int INVALID_STAY_DATES_CODE = 1012;
    private static final List<Integer> EXPECTED_ORDER =
            List.of(FIRST_ROOM_WITH_ZERO_BOOKINGS, SECOND_ROOM_WITH_ZERO_BOOKINGS, ROOM_WITH_ONE_BOOKING);

    private final RestClient hotelClient;
    private final HotelTestJwt testJwt;

    @Autowired
    GetRecommendedRoomsTest(RestClient hotelClient, HotelTestJwt testJwt) {
        this.hotelClient = hotelClient;
        this.testJwt = testJwt;
    }

    @Test
    void recommendsOnlyFreeRoomsUsingBookingCountThenId() {
        // Arrange
        var request = recommendations(STAY + "&size=100", USER);

        // Act
        var response = request.retrieve().toEntity(String.class);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(OK);
        var body = JsonPath.parse(response.getBody());
        var roomIds = body.<List<Integer>>read("$.rooms[*].id");
        assertThat(roomIds).doesNotContain(UNAVAILABLE_ROOM, BOOKED_ROOM);
        assertThat(roomIds.stream().filter(EXPECTED_ORDER::contains).toList()).isEqualTo(EXPECTED_ORDER);
        assertThat(body.<Integer>read("$.total_elements")).isEqualTo(roomIds.size());
    }

    @Test
    void pagesAcrossSortedRecommendations() {
        // Arrange
        var firstPage = recommendations(STAY + "&size=100", USER).retrieve().body(String.class);
        var allIds = JsonPath.<List<Integer>>read(firstPage, "$.rooms[*].id");
        var page = allIds.indexOf(FIRST_ROOM_WITH_ZERO_BOOKINGS);
        assertThat(page).isNotNegative();
        var request = recommendations(STAY + "&page=" + page + "&size=1", USER);

        // Act
        var response = request.retrieve().toEntity(String.class);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(OK);
        var body = JsonPath.parse(response.getBody());
        assertThat(body.<Integer>read("$.page")).isEqualTo(page);
        assertThat(body.<Integer>read("$.size")).isEqualTo(1);
        assertThat(body.<List<Integer>>read("$.rooms[*].id")).containsExactly(FIRST_ROOM_WITH_ZERO_BOOKINGS);
    }

    @Test
    void rejectsInvalidStayDates() {
        // Arrange
        var request = recommendations("?start_date=2026-12-05&end_date=2026-12-05", USER);

        // Act
        var error = catchThrowable(() -> request.retrieve().toBodilessEntity());

        // Assert
        assertThat(error).isInstanceOfSatisfying(HttpClientErrorException.BadRequest.class, response ->
                assertThat(JsonPath.<Integer>read(response.getResponseBodyAsString(), "$.error_code"))
                        .isEqualTo(INVALID_STAY_DATES_CODE)
        );
    }

    @Test
    void requiresAuthentication() {
        // Arrange
        var request = hotelClient.get().uri(RECOMMEND + STAY);

        // Act
        var error = catchThrowable(() -> request.retrieve().toBodilessEntity());

        // Assert
        assertThat(error).isInstanceOf(HttpClientErrorException.Unauthorized.class);
    }

    @Test
    void requiresUserRole() {
        // Arrange
        var request = recommendations(STAY, "ADMIN");

        // Act
        var error = catchThrowable(() -> request.retrieve().toBodilessEntity());

        // Assert
        assertThat(error).isInstanceOf(HttpClientErrorException.Forbidden.class);
    }

    private RestClient.RequestHeadersSpec<?> recommendations(String query, String role) {
        var token = testJwt.forRole(role);
        return hotelClient.get()
                .uri(RECOMMEND + query)
                .headers(headers -> headers.setBearerAuth(token));
    }

}
