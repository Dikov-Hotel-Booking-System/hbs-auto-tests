package ru.mephi.hbs.autotests.hotel.endpoint;

import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;
import ru.mephi.hbs.autotests.hotel.config.HotelTestConfiguration;
import ru.mephi.hbs.autotests.hotel.security.HotelTestJwt;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.awaitility.Awaitility.await;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.NONE;
import static org.springframework.http.HttpStatus.OK;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.http.MediaType.TEXT_PLAIN;

@SpringBootTest(classes = HotelTestConfiguration.class, webEnvironment = NONE)
class CreateHotelTest {

    private static final String HOTELS = "/api/hotels";
    private static final String ADMIN = "ADMIN";
    private static final String USER = "USER";
    private static final String NAME = "name";
    private static final String ADDRESS = "address";
    private static final int VALIDATION_ERROR_CODE = 9001;
    private static final int PAGE_SIZE = 100;
    private static final String REQUEST = JsonPath.parse(Map.of("name", NAME, "address", ADDRESS)).jsonString();

    private final RestClient hotelClient;
    private final RestClient gatewayClient;
    private final HotelTestJwt hotelJwt;

    @Autowired
    CreateHotelTest(
            RestClient hotelClient,
            HotelTestJwt hotelJwt,
            @Value("${HBS_GATEWAY_URL:http://127.0.0.1:18080}") String gatewayUrl
    ) {
        this.hotelClient = hotelClient;
        this.gatewayClient = hotelClient.mutate().baseUrl(gatewayUrl).build();
        this.hotelJwt = hotelJwt;
    }

    @Test
    void adminCreatesHotelThroughGateway() {
        // Arrange
        var adminToken = hotelJwt.forRole(ADMIN);
        var userToken = hotelJwt.forRole(USER);
        waitForHotelRoute(userToken);

        // Act
        var response = createHotelRequest(gatewayClient, adminToken).body(REQUEST).retrieve().toEntity(String.class);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(OK);
        var createdHotel = JsonPath.<Map<String, Object>>read(response.getBody(), "$");
        assertThat(((Number) createdHotel.get("id")).longValue()).isPositive();
        assertThat(createdHotel).containsEntry("name", NAME).containsEntry("address", ADDRESS);

        var firstPage = getHotelsPage(userToken, 0);
        var lastPageNumber = firstPage.<Integer>read("$.total_pages") - 1;
        var lastPage = lastPageNumber == 0 ? firstPage : getHotelsPage(userToken, lastPageNumber);
        assertThat(lastPage.<List<Map<String, Object>>>read("$.hotels")).contains(createdHotel);
    }

    @Test
    void userCannotCreateHotel() {
        // Arrange
        var token = hotelJwt.forRole(USER);
        var request = createHotelRequest(hotelClient, token).body(REQUEST);

        // Act
        var error = catchThrowable(() -> request.retrieve().toBodilessEntity());

        // Assert
        assertThat(error).isInstanceOf(HttpClientErrorException.Forbidden.class);
    }

    @Test
    void requiresAuthentication() {
        // Arrange
        var request = createHotelRequest(hotelClient, null).body(REQUEST);

        // Act
        var error = catchThrowable(() -> request.retrieve().toBodilessEntity());

        // Assert
        assertThat(error).isInstanceOf(HttpClientErrorException.Unauthorized.class);
    }

    @Test
    void returnsFieldErrorWhenAddressIsBlank() {
        // Arrange
        var token = hotelJwt.forRole(ADMIN);
        var body = JsonPath.parse(Map.of("name", NAME, "address", " ")).jsonString();
        var request = createHotelRequest(hotelClient, token).body(body);

        // Act
        var error = catchThrowable(() -> request.retrieve().toBodilessEntity());

        // Assert
        assertThat(error).isInstanceOfSatisfying(HttpClientErrorException.BadRequest.class, badRequest -> {
            var errorBody = JsonPath.parse(badRequest.getResponseBodyAsString());
            assertThat(errorBody.<Integer>read("$.error_code")).isEqualTo(VALIDATION_ERROR_CODE);
            assertThat(errorBody.<List<String>>read("$.field_errors[*].field")).containsExactly("address");
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"{", "null"})
    void returnsValidationErrorWhenBodyIsUnreadable(String body) {
        // Arrange
        var token = hotelJwt.forRole(ADMIN);
        var request = createHotelRequest(hotelClient, token).body(body);

        // Act
        var error = catchThrowable(() -> request.retrieve().toBodilessEntity());

        // Assert
        assertThat(error).isInstanceOfSatisfying(HttpClientErrorException.BadRequest.class, badRequest -> {
            var response = JsonPath.parse(badRequest.getResponseBodyAsString());
            assertThat(response.<Integer>read("$.error_code")).isEqualTo(VALIDATION_ERROR_CODE);
            assertThat(response.<List<?>>read("$.field_errors")).isEmpty();
        });
    }

    @Test
    void rejectsUnsupportedContentType() {
        // Arrange
        var token = hotelJwt.forRole(ADMIN);
        var request = createHotelRequest(hotelClient, token).contentType(TEXT_PLAIN).body("body");

        // Act
        var error = catchThrowable(() -> request.retrieve().toBodilessEntity());

        // Assert
        assertThat(error).isInstanceOf(HttpClientErrorException.UnsupportedMediaType.class);
    }

    private RestClient.RequestBodySpec createHotelRequest(RestClient client, String token) {
        var request = client.post().uri(HOTELS).contentType(APPLICATION_JSON);
        if (token != null) {
            request.headers(headers -> headers.setBearerAuth(token));
        }
        return request;
    }

    private void waitForHotelRoute(String token) {
        await().atMost(Duration.ofSeconds(60)).pollInterval(Duration.ofSeconds(1))
                .ignoreException(HttpServerErrorException.ServiceUnavailable.class)
                .untilAsserted(() -> {
                    var response = gatewayClient.get().uri(HOTELS + "?size=1")
                            .headers(headers -> headers.setBearerAuth(token))
                            .retrieve()
                            .toBodilessEntity();
                    assertThat(response.getStatusCode()).isEqualTo(OK);
                });
    }

    private DocumentContext getHotelsPage(String token, int page) {
        var body = hotelClient.get()
                .uri(HOTELS + "?page={page}&size={size}", page, PAGE_SIZE)
                .headers(headers -> headers.setBearerAuth(token))
                .retrieve()
                .body(String.class);
        return JsonPath.parse(body);
    }

}
