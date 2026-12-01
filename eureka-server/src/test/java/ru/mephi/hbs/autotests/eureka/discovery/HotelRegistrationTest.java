package ru.mephi.hbs.autotests.eureka.discovery;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import ru.mephi.hbs.autotests.eureka.config.EurekaTestConfiguration;

import java.net.URI;
import java.time.Duration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.boot.test.context.SpringBootTest.WebEnvironment.NONE;
import static org.springframework.http.MediaType.APPLICATION_JSON;

@SpringBootTest(classes = EurekaTestConfiguration.class, webEnvironment = NONE)
class HotelRegistrationTest {

    private static final String HOTEL_APPLICATION = "HBS-HOTEL-SERVICE";

    private final RestClient eurekaClient;
    private final URI hotelUrl;

    @Autowired
    HotelRegistrationTest(
            RestClient eurekaClient,
            @Value("${HBS_HOTEL_URL:http://127.0.0.1:18083}") URI hotelUrl
    ) {
        this.eurekaClient = eurekaClient;
        this.hotelUrl = hotelUrl;
    }

    @Test
    void registersRunningHotelInstance() {
        // Arrange
        var registryPath = "/eureka/apps/" + HOTEL_APPLICATION;
        var expectedPort = hotelUrl.getPort();

        await().atMost(Duration.ofSeconds(60)).pollInterval(Duration.ofSeconds(1))
                .ignoreException(HttpClientErrorException.NotFound.class)
                .untilAsserted(() -> {
                    // Act
                    var response = eurekaClient.get()
                            .uri(registryPath)
                            .accept(APPLICATION_JSON)
                            .retrieve()
                            .body(String.class);

                    // Assert
                    var body = JsonPath.parse(response);
                    assertThat(body.<String>read("$.application.name")).isEqualTo(HOTEL_APPLICATION);
                    var ports = body.<List<Integer>>read("$.application.instance[?(@.status == 'UP')].port['$']");
                    assertThat(ports).contains(expectedPort);
                });
    }

}
