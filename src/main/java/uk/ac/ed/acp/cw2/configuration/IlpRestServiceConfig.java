package uk.ac.ed.acp.cw2.configuration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.web.client.RestTemplate;

import java.net.URL;

@Configuration
@EnableScheduling
public class IlpRestServiceConfig {
    @Value("${ilp.service.url:#{null}}")
    private String ilpServiceUrl;

    @Bean
    public RestTemplate restTemplate() {
        return new RestTemplate();
    }

    @Bean(name = "ilpEndpoint")
    public String ilpEndpoint() {
        String endpoint = System.getenv("ILP_ENDPOINT");

        if (endpoint == null || endpoint.isBlank()) {
            endpoint = "https://ilp-rest-2025-bvh6e9hschfagrgy.ukwest-01.azurewebsites.net/";
        }

        if (!endpoint.endsWith("/")) {
            endpoint += "/";
        }

        return endpoint;
    }
}
