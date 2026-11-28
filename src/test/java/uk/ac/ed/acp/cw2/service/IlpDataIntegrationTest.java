package uk.ac.ed.acp.cw2.service;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import uk.ac.ed.acp.cw2.configuration.IlpRestServiceConfig;
import uk.ac.ed.acp.cw2.testing.ReferenceHttpServer;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.*;

class IlpDataIntegrationTest {
    @Test
    void mapsAllReferenceResourcesOverHttp() {
        try (ReferenceHttpServer upstream = ReferenceHttpServer.start()) {
            var data = new IlpDataService(new IlpRestServiceConfig().restTemplate(), upstream.endpoint());
            var drones = data.getDrones();
            var assignments = data.getDronesForServicePoints();
            var bases = data.getServicePoints();
            var areas = data.getRestrictedAreas();

            assertEquals(List.of("ambient", "cooler", "heater"), drones.stream().map(d -> d.id()).toList());
            assertTrue(drones.get(1).capability().cooling());
            assertFalse(drones.get(1).capability().heating());
            assertEquals(5.0, drones.get(1).capability().capacity());
            assertEquals(1, assignments.getFirst().servicePointId());
            var cooler = assignments.getFirst().drones().get(1);
            assertEquals("cooler", cooler.id());
            var slot = cooler.availability().getFirst();
            assertEquals(DayOfWeek.MONDAY, slot.dayOfWeek());
            assertEquals(LocalTime.of(9, 0), slot.from());
            assertEquals(LocalTime.of(17, 0), slot.until());
            assertEquals(4.0, bases.getFirst().location().alt());
            assertEquals(List.of(90, 91), areas.stream().map(a -> a.id()).toList());
            assertEquals(120.0, areas.getFirst().limits().upper());
            assertEquals(areas.getFirst().vertices().getFirst(), areas.getFirst().vertices().getLast());
            assertEquals(List.of("GET /drones.json", "GET /drones-for-service-points.json",
                    "GET /service-points.json", "GET /restricted-areas.json"), upstream.requests());
        }
    }

    @Test
    void failedOrMalformedResponsesFollowTheEmptyListContract() {
        var client = new IlpRestServiceConfig().restTemplate();
        var upstream = MockRestServiceServer.bindTo(client).build();
        var data = new IlpDataService(client, "http://reference.test/");
        upstream.expect(requestTo("http://reference.test/drones.json"))
                .andRespond(withStatus(HttpStatus.NOT_FOUND));
        upstream.expect(requestTo("http://reference.test/drones-for-service-points.json"))
                .andRespond(withSuccess("[{\"drones\":[", MediaType.APPLICATION_JSON));
        upstream.expect(requestTo("http://reference.test/service-points.json"))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));
        upstream.expect(requestTo("http://reference.test/restricted-areas.json"))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE));

        assertAll(
                () -> assertEquals(List.of(), data.getDrones()),
                () -> assertEquals(List.of(), data.getDronesForServicePoints()),
                () -> assertEquals(List.of(), data.getServicePoints()),
                () -> assertEquals(List.of(), data.getRestrictedAreas()));
        upstream.verify();
    }
}
