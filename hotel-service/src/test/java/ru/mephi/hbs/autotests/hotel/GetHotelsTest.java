package ru.mephi.hbs.autotests.hotel;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.NONE;

@SpringBootTest(classes = HotelTestConfiguration.class, webEnvironment = NONE)
class GetHotelsTest {

    private static final String GET_HOTELS = "/api/hotels";
    private static final String USER = "USER";
    private static final int DEFAULT_PAGE_SIZE = 20;

    private final RestClient hotelClient;
    private final JwtEncoder jwtEncoder;

    @Autowired
    GetHotelsTest(RestClient hotelClient, JwtEncoder jwtEncoder) {
        this.hotelClient = hotelClient;
        this.jwtEncoder = jwtEncoder;
    }

    @Test
    void returnsHotelsWithDefaultPagination() {
        // Arrange
        var token = tokenFor(USER);

        // Act
        var response = hotelClient.get()
                .uri(GET_HOTELS)
                .headers(headers -> headers.setBearerAuth(token))
                .retrieve()
                .toEntity(String.class);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        var body = JsonPath.parse(response.getBody());
        assertThat(body.<Integer>read("$.page")).isZero();
        assertThat(body.<Integer>read("$.size")).isEqualTo(DEFAULT_PAGE_SIZE);
        var hotels = body.<List<?>>read("$.hotels");
        var totalElements = body.<Number>read("$.total_elements").longValue();
        var totalPages = body.<Number>read("$.total_pages").longValue();
        assertThat(hotels.size()).isLessThanOrEqualTo(DEFAULT_PAGE_SIZE);
        assertThat(totalElements).isGreaterThanOrEqualTo(hotels.size());
        assertThat(totalPages).isEqualTo(Math.ceilDiv(totalElements, DEFAULT_PAGE_SIZE));
        var ids = body.<List<Number>>read("$.hotels[*].id");
        assertThat(ids).hasSameSizeAs(hotels);
        assertThat(ids.stream().map(Number::longValue).toList()).isSorted();
        assertThat(body.<List<String>>read("$.hotels[*].name")).hasSameSizeAs(hotels);
        assertThat(body.<List<String>>read("$.hotels[*].address")).hasSameSizeAs(hotels);
    }

    @Test
    void usesRequestedPageAndSize() {
        // Arrange
        var token = tokenFor(USER);
        var page = 1;
        var size = 1;
        var firstPage = hotelClient.get()
                .uri(GET_HOTELS + "?page=0&size={size}", page * size + size)
                .headers(headers -> headers.setBearerAuth(token))
                .retrieve()
                .body(String.class);
        var expectedHotels = JsonPath.parse(firstPage).<List<?>>read("$.hotels").stream()
                .skip((long) page * size)
                .limit(size)
                .toList();

        // Act
        var response = hotelClient.get()
                .uri(GET_HOTELS + "?page={page}&size={size}", page, size)
                .headers(headers -> headers.setBearerAuth(token))
                .retrieve()
                .toEntity(String.class);

        // Assert
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        var body = JsonPath.parse(response.getBody());
        assertThat(body.<Integer>read("$.page")).isEqualTo(page);
        assertThat(body.<Integer>read("$.size")).isEqualTo(size);
        assertThat(body.<List<?>>read("$.hotels")).isEqualTo(expectedHotels);
    }

    @Test
    void requiresAuthentication() {
        // Arrange
        var request = hotelClient.get().uri(GET_HOTELS);

        // Act
        var error = catchThrowable(() -> request.retrieve().toBodilessEntity());

        // Assert
        assertThat(error).isInstanceOf(HttpClientErrorException.Unauthorized.class);
    }

    @Test
    void rejectsTokensWithoutUserRole() {
        // Arrange
        var token = tokenFor("ADMIN");
        var request = hotelClient.get()
                .uri(GET_HOTELS)
                .headers(headers -> headers.setBearerAuth(token));

        // Act
        var error = catchThrowable(() -> request.retrieve().toBodilessEntity());

        // Assert
        assertThat(error).isInstanceOf(HttpClientErrorException.Forbidden.class);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 101})
    void rejectsInvalidPageSize(int size) {
        // Arrange
        var token = tokenFor(USER);
        var request = hotelClient.get()
                .uri(GET_HOTELS + "?size={size}", size)
                .headers(headers -> headers.setBearerAuth(token));

        // Act
        var error = catchThrowable(() -> request.retrieve().toBodilessEntity());

        // Assert
        assertThat(error).isInstanceOf(HttpClientErrorException.BadRequest.class);
    }

    private String tokenFor(String role) {
        var now = Instant.now();
        var claims = JwtClaimsSet.builder()
                .issuer("hbs-booking-service")
                .subject("10001")
                .audience(List.of("hbs-api"))
                .issuedAt(now)
                .expiresAt(now.plusSeconds(300))
                .claim("role", role)
                .build();

        return jwtEncoder.encode(JwtEncoderParameters.from(claims)).getTokenValue();
    }
}
