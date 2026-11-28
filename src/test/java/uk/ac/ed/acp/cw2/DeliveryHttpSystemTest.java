package uk.ac.ed.acp.cw2;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.annotation.DirtiesContext;
import uk.ac.ed.acp.cw2.dto.CalcDeliveryPathResponse;
import uk.ac.ed.acp.cw2.dto.MedDispatchRec;
import uk.ac.ed.acp.cw2.testing.ReferenceFixtures;
import uk.ac.ed.acp.cw2.testing.ReferenceHttpServer;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static uk.ac.ed.acp.cw2.testing.PlanChecks.assertCompletedSafely;
import static uk.ac.ed.acp.cw2.testing.PlanChecks.assertSingleFixturePlan;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@DirtiesContext
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class DeliveryHttpSystemTest {
    private static final Duration RESPONSE_LIMIT = Duration.ofSeconds(30);

    @LocalServerPort
    private int port;

    @Autowired
    private ObjectMapper json;

    @Autowired
    private ReferenceHttpServer upstream;

    @Test
    @Order(1)
    void f04F09M01CompleteDeliveryRequestOverHttp() throws Exception {
        String body = ReferenceFixtures.text("single-delivery.json");
        var dispatch = ReferenceFixtures.singleDelivery().getFirst();
        var regions = ReferenceFixtures.regions();

        var outbound = request("calcDeliveryPath", body);
        var client = client();
        long started = System.nanoTime();
        HttpResponse<String> response;
        long elapsed;
        try {
            response = client.send(outbound, HttpResponse.BodyHandlers.ofString());
            elapsed = System.nanoTime() - started;
        } catch (java.net.http.HttpTimeoutException ex) {
            System.out.printf("M01 workload=http-single phase=first-request run=1 timeout=true%n");
            throw ex;
        } catch (IOException ex) {
            System.out.printf("M01 workload=http-single phase=first-request run=1 correct=false error=%s%n", ex);
            throw ex;
        }
        boolean correct = false;
        try {
            assertEquals(200, response.statusCode(), response::body);
            var plan = json.readValue(response.body(), CalcDeliveryPathResponse.class);
            assertSingleFixturePlan(plan, regions, dispatch);
            assertTrue(upstream.requests().containsAll(List.of("GET /drones.json",
                    "GET /drones-for-service-points.json", "GET /service-points.json",
                    "GET /restricted-areas.json")));
            correct = true;
        } finally {
            System.out.printf(java.util.Locale.ROOT,
                    "M01 workload=http-single phase=first-request run=1 elapsed_ms=%.3f status=%d correct=%s timeout=false%n",
                    elapsed / 1_000_000.0, response.statusCode(), correct);
        }
        assertTrue(elapsed <= RESPONSE_LIMIT.toNanos(),
                () -> "HTTP request took " + Duration.ofNanos(elapsed));
    }

    @Test
    void f09HttpDeliveryCannotCrossARestrictedRegionBetweenWaypoints() throws Exception {
        var requests = json.readTree(ReferenceFixtures.text("single-delivery.json"));
        var destination = (ObjectNode) requests.get(0).get("delivery");
        destination.put("lng", -.0002);
        var dispatch = json.treeToValue(requests.get(0), MedDispatchRec.class);
        var response = client().send(request("calcDeliveryPath", json.writeValueAsString(requests)),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode(), response::body);
        var plan = json.readValue(response.body(), CalcDeliveryPathResponse.class);
        assertCompletedSafely(plan, List.of(dispatch),
                ReferenceFixtures.regions());
    }

    @Test
    void f04ReturnsOnlyTheEligibleDroneOverHttp() throws Exception {
        var response = client().send(request("queryAvailableDrones", ReferenceFixtures.text("single-delivery.json")),
                HttpResponse.BodyHandlers.ofString());
        assertEquals(200, response.statusCode(), response::body);
        assertArrayEquals(new String[]{"cooler"}, json.readValue(response.body(), String[].class));
    }

    @ParameterizedTest(name = "invalid {0} is rejected")
    @CsvSource({"2026-11-30, 2026-02-30", "12:00:00, 25:00:00"})
    void f04MalformedDispatchDateOrTimeReturnsBadRequest(String validValue, String invalidValue) throws Exception {
        String body = ReferenceFixtures.text("single-delivery.json").replace(validValue, invalidValue);
        var response = client().send(request("queryAvailableDrones", body), HttpResponse.BodyHandlers.ofString());
        assertEquals(400, response.statusCode(), response::body);
    }

    @ParameterizedTest(name = "duplicate ID on {0}, second date {1}")
    @CsvSource({
            "calcDeliveryPath, 2026-11-30",
            "calcDeliveryPath, 2026-12-01",
            "calcDeliveryPathAsGeoJson, 2026-11-30"
    })
    void duplicateDispatchIdsCannotProduceAnAmbiguousPlan(String operation, String secondDate) throws Exception {
        var requests = (ArrayNode) json.readTree(ReferenceFixtures.text("single-delivery.json"));
        ObjectNode duplicate = ((ObjectNode) requests.get(0)).deepCopy();
        duplicate.put("date", secondDate);
        requests.add(duplicate);
        var response = client().send(request(operation, json.writeValueAsString(requests)),
                HttpResponse.BodyHandlers.ofString());

        assertEquals(400, response.statusCode(), response::body);
        assertEquals("Duplicate dispatch ID: 17. Each dispatch must have a unique ID.",
                json.readTree(response.body()).path("message").asText());
    }

    @Test
    void f09UnreachableDeliveryProducesAnEmptyGeoJsonCollection() throws Exception {
        var requests = json.readTree(ReferenceFixtures.text("single-delivery.json"));
        var destination = (ObjectNode) requests.get(0).get("delivery");
        destination.put("lng", .1);
        var response = client().send(request("calcDeliveryPathAsGeoJson", json.writeValueAsString(requests)),
                HttpResponse.BodyHandlers.ofString());

        assertEquals(200, response.statusCode(), response::body);
        var collection = json.readTree(response.body());
        assertEquals("FeatureCollection", collection.path("type").asText());
        assertTrue(collection.path("features").isArray());
        assertTrue(collection.path("features").isEmpty());
    }

    private HttpRequest request(String operation, String body) {
        return HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1/" + operation))
                .timeout(RESPONSE_LIMIT)
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
    }

    private static HttpClient client() {
        return HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class ControlledReferenceData {
        @Bean(destroyMethod = "close")
        ReferenceHttpServer referenceHttpServer() {
            return ReferenceHttpServer.start();
        }

        @Bean
        @Primary
        @Qualifier("ilpEndpoint")
        String testIlpEndpoint(ReferenceHttpServer server) {
            return server.endpoint();
        }
    }
}
