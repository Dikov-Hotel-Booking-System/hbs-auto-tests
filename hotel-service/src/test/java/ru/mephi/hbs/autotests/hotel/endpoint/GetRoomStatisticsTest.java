package ru.mephi.hbs.autotests.hotel.endpoint;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import ru.mephi.hbs.autotests.hotel.config.HotelTestConfiguration;
import ru.mephi.hbs.autotests.hotel.security.HotelTestJwt;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.NONE;
import static org.springframework.http.HttpStatus.OK;

@SpringBootTest(classes = HotelTestConfiguration.class, webEnvironment = NONE)
class GetRoomStatisticsTest {

    private static final String STATISTICS = "/api/rooms/statistics";
    private static final String ADMIN = "ADMIN";
    private static final int DEFAULT_SIZE = 20;
    private static final int UNAVAILABLE_ROOM_ID = 201;
    private static final int AVAILABLE_ROOM_ID = 202;
    private static final int VALIDATION_ERROR_CODE = 9001;

    private final RestClient hotelClient;
    private final HotelTestJwt testJwt;

    @Autowired
    GetRoomStatisticsTest(RestClient hotelClient, HotelTestJwt testJwt) {
        this.hotelClient = hotelClient;
        this.testJwt = testJwt;
    }

    @Test
    void returnsSavedCountsForAvailableAndUnavailableRooms() {
        // Arrange
        var request = statisticsRequest(STATISTICS + "?size=100", ADMIN);

        // Act
        var response = request.retrieve().toEntity(String.class);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(OK);
        var body = JsonPath.parse(response.getBody());
        var rooms = body.<List<Map<String, Object>>>read("$.rooms");
        assertThat(rooms)
                .anySatisfy(room -> assertThat(room)
                        .containsEntry("id", UNAVAILABLE_ROOM_ID)
                        .containsEntry("number", "201")
                        .containsEntry("times_booked", 1)
                        .hasEntrySatisfying("hotel_id", id -> assertThat(((Number) id).longValue()).isPositive())
                )
                .anySatisfy(room -> assertThat(room)
                        .containsEntry("id", AVAILABLE_ROOM_ID)
                        .containsEntry("number", "202")
                        .containsEntry("times_booked", 2)
                );
    }

    @Test
    void usesDefaultPaginationAndSortsByRoomId() {
        // Arrange
        var request = statisticsRequest(STATISTICS, ADMIN);

        // Act
        var response = request.retrieve().toEntity(String.class);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(OK);
        var body = JsonPath.parse(response.getBody());
        var totalElements = body.<Number>read("$.total_elements").longValue();
        var ids = body.<List<Number>>read("$.rooms[*].id");
        assertThat(body.<Integer>read("$.page")).isZero();
        assertThat(body.<Integer>read("$.size")).isEqualTo(DEFAULT_SIZE);
        assertThat(ids).hasSize((int) Math.min(totalElements, DEFAULT_SIZE));
        assertThat(ids.stream().map(Number::longValue).toList()).isSorted();
        assertThat(body.<Number>read("$.total_pages").longValue())
                .isEqualTo(Math.ceilDiv(totalElements, DEFAULT_SIZE));
    }

    @Test
    void returnsRequestedPage() {
        // Arrange
        var firstPage = statisticsRequest(STATISTICS + "?page=0&size=2", ADMIN).retrieve().body(String.class);
        var secondRoom = JsonPath.read(firstPage, "$.rooms[1]");
        var request = statisticsRequest(STATISTICS + "?page=1&size=1", ADMIN);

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
    @ValueSource(strings = {"page=-1", "size=0", "size=101"})
    void rejectsInvalidPagination(String query) {
        // Arrange
        var request = statisticsRequest(STATISTICS + "?" + query, ADMIN);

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
        var request = hotelClient.get().uri(STATISTICS);

        // Act
        var error = catchThrowable(() -> request.retrieve().toBodilessEntity());

        // Assert
        assertThat(error).isInstanceOf(HttpClientErrorException.Unauthorized.class);
    }

    @Test
    void requiresAdminRole() {
        // Arrange
        var request = statisticsRequest(STATISTICS, "USER");

        // Act
        var error = catchThrowable(() -> request.retrieve().toBodilessEntity());

        // Assert
        assertThat(error).isInstanceOf(HttpClientErrorException.Forbidden.class);
    }

    private RestClient.RequestHeadersSpec<?> statisticsRequest(String path, String role) {
        var token = testJwt.forRole(role);
        return hotelClient.get()
                .uri(path)
                .headers(headers -> headers.setBearerAuth(token));
    }

}
