package ru.mephi.hbs.autotests.hotel.endpoint;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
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
class GetAvailableRoomsTest {

    private static final String ROOMS = "/api/rooms";
    private static final String DURING_RESERVATION = "?start_date=2026-12-05&end_date=2026-12-06";
    private static final String USER = "USER";
    private static final int UNAVAILABLE_ROOM = 201;
    private static final int BOOKED_ROOM = 202;
    private static final int RELEASED_ROOM = 203;
    private static final int FREE_ROOM = 204;
    private static final int DEFAULT_SIZE = 20;
    private static final int INVALID_STAY_DATES_CODE = 1012;
    private static final int VALIDATION_ERROR_CODE = 9001;

    private final RestClient hotelClient;
    private final HotelTestJwt testJwt;

    @Autowired
    GetAvailableRoomsTest(RestClient hotelClient, HotelTestJwt testJwt) {
        this.hotelClient = hotelClient;
        this.testJwt = testJwt;
    }

    @Test
    void returnsAvailableRoomsAndCountsOnlyMatchingRooms() {
        // Arrange
        var request = roomsRequest(DURING_RESERVATION + "&size=100", USER);

        // Act
        var response = request.retrieve().toEntity(String.class);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(OK);
        var body = JsonPath.parse(response.getBody());
        var ids = body.<List<Integer>>read("$.rooms[*].id");
        assertThat(ids).isSorted().contains(RELEASED_ROOM, FREE_ROOM).doesNotContain(UNAVAILABLE_ROOM, BOOKED_ROOM);
        assertThat(body.<Integer>read("$.total_elements")).isEqualTo(ids.size());
    }

    @ParameterizedTest
    @CsvSource({"2026-12-04, 2026-12-05", "2026-12-06, 2026-12-07"})
    void allowsStaysThatTouchReservationBoundary(String startDate, String endDate) {
        // Arrange
        var request = roomsRequest("?start_date=" + startDate + "&end_date=" + endDate + "&size=100", USER);

        // Act
        var response = request.retrieve().toEntity(String.class);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(OK);
        assertThat(JsonPath.<List<Integer>>read(response.getBody(), "$.rooms[*].id")).contains(BOOKED_ROOM);
    }

    @Test
    void usesDefaultPagination() {
        // Arrange
        var request = roomsRequest(DURING_RESERVATION, USER);

        // Act
        var response = request.retrieve().toEntity(String.class);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(OK);
        var body = JsonPath.parse(response.getBody());
        assertThat(body.<Integer>read("$.page")).isZero();
        assertThat(body.<Integer>read("$.size")).isEqualTo(DEFAULT_SIZE);
        var total = body.<Integer>read("$.total_elements");
        assertThat(body.<Integer>read("$.total_pages")).isEqualTo(Math.ceilDiv(total, DEFAULT_SIZE));
        assertThat(body.<List<?>>read("$.rooms")).hasSize(Math.min(DEFAULT_SIZE, total));
    }

    @Test
    void returnsRequestedPage() {
        // Arrange
        var firstPage = roomsRequest(DURING_RESERVATION + "&size=2", USER).retrieve().body(String.class);
        var secondRoom = JsonPath.<Object>read(firstPage, "$.rooms[1]");
        var request = roomsRequest(DURING_RESERVATION + "&page=1&size=1", USER);

        // Act
        var response = request.retrieve().toEntity(String.class);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(OK);
        var body = JsonPath.parse(response.getBody());
        assertThat(body.<Integer>read("$.page")).isEqualTo(1);
        assertThat(body.<Integer>read("$.size")).isEqualTo(1);
        assertThat(body.<List<Object>>read("$.rooms")).containsExactly(secondRoom);
    }

    @ParameterizedTest
    @ValueSource(strings = {"2026-12-05", "2026-12-04"})
    void rejectsCheckoutOnOrBeforeCheckin(String endDate) {
        // Arrange
        var request = roomsRequest("?start_date=2026-12-05&end_date=" + endDate, USER);

        // Act
        var error = catchThrowable(() -> request.retrieve().toBodilessEntity());

        // Assert
        assertThat(error).isInstanceOfSatisfying(HttpClientErrorException.BadRequest.class, response ->
                assertThat(JsonPath.<Integer>read(response.getResponseBodyAsString(), "$.error_code"))
                        .isEqualTo(INVALID_STAY_DATES_CODE)
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "?end_date=2026-12-06",
            "?start_date=2026-12-05",
            "?start_date=invalid&end_date=2026-12-06",
            DURING_RESERVATION + "&size=0",
    })
    void rejectsInvalidQueryParameters(String query) {
        // Arrange
        var request = roomsRequest(query, USER);

        // Act
        var error = catchThrowable(() -> request.retrieve().toBodilessEntity());

        // Assert
        assertThat(error).isInstanceOfSatisfying(HttpClientErrorException.BadRequest.class, response ->
                assertThat(JsonPath.<Integer>read(response.getResponseBodyAsString(), "$.error_code"))
                        .isEqualTo(VALIDATION_ERROR_CODE)
        );
    }

    @Test
    void requiresAuthentication() {
        // Arrange
        var request = hotelClient.get().uri(ROOMS + DURING_RESERVATION);

        // Act
        var error = catchThrowable(() -> request.retrieve().toBodilessEntity());

        // Assert
        assertThat(error).isInstanceOf(HttpClientErrorException.Unauthorized.class);
    }

    @Test
    void requiresUserRole() {
        // Arrange
        var request = roomsRequest(DURING_RESERVATION, "ADMIN");

        // Act
        var error = catchThrowable(() -> request.retrieve().toBodilessEntity());

        // Assert
        assertThat(error).isInstanceOf(HttpClientErrorException.Forbidden.class);
    }

    private RestClient.RequestHeadersSpec<?> roomsRequest(String query, String role) {
        var token = testJwt.forRole(role);
        return hotelClient.get()
                .uri(ROOMS + query)
                .headers(headers -> headers.setBearerAuth(token));
    }

}
