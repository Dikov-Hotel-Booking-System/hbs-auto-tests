package ru.mephi.hbs.autotests.booking.config;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.web.client.RestClient;
import ru.mephi.hbs.autotests.hotel.config.HotelTestConfiguration;

@SpringBootConfiguration(proxyBeanMethods = false)
@Import(HotelTestConfiguration.class)
public class BookingTestConfiguration {

    @Bean
    RestClient bookingClient(
            @Qualifier("hotelClient") RestClient hotelClient,
            @Value("${HBS_GATEWAY_URL:http://127.0.0.1:18080}") String gatewayUrl
    ) {
        return hotelClient.mutate().baseUrl(gatewayUrl).build();
    }

}
