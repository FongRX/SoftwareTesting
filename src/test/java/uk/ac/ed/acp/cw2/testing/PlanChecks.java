package uk.ac.ed.acp.cw2.testing;

import uk.ac.ed.acp.cw2.data.LngLat;
import uk.ac.ed.acp.cw2.dto.CalcDeliveryPathResponse;
import uk.ac.ed.acp.cw2.dto.MedDispatchRec;
import uk.ac.ed.acp.cw2.dto.RestrictedAreaDto;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

public final class PlanChecks {
    private static final LngLat BASE = new LngLat(0.0, 0.0);

    private PlanChecks() {}

    public static void assertSingleFixturePlan(CalcDeliveryPathResponse plan, List<RestrictedAreaDto> regions,
                                               MedDispatchRec dispatch) {
        assertEquals(1, plan.dronePaths().size());
        var itinerary = plan.dronePaths().getFirst();
        assertEquals("cooler", itinerary.droneId());
        assertEquals(2, itinerary.deliveries().size());
        assertEquals(dispatch.id(), itinerary.deliveries().getFirst().deliveryId());
        assertNull(itinerary.deliveries().getLast().deliveryId());
        // This fixture takes one step and hovers at the destination, followed by one return step.
        // The API includes three outbound and two return coordinates in its move accounting.
        assertEquals(5, plan.totalMoves());
        assertEquals(4.50, plan.totalCost(), 1e-9);
        assertCompletedSafely(plan, List.of(dispatch), regions);
    }

    public static void assertCompletedSafely(CalcDeliveryPathResponse plan, List<MedDispatchRec> dispatches,
                                            List<RestrictedAreaDto> regions) {
        Map<Integer, MedDispatchRec.Delivery> outstanding = new HashMap<>();
        for (var dispatch : dispatches) {
            assertNull(outstanding.put(dispatch.id(), dispatch.delivery()), "test fixture has duplicate IDs");
        }
        for (var itinerary : plan.dronePaths()) {
            var flight = new ArrayList<LngLat>();
            for (var leg : itinerary.deliveries()) {
                String label = "drone=" + itinerary.droneId() + ", delivery=" + leg.deliveryId();
                assertFalse(leg.flightPath().isEmpty(), label + " has an empty leg");
                LngLat last = leg.flightPath().getLast();
                flight.addAll(leg.flightPath());
                if (leg.deliveryId() == null) {
                    assertWithinOneStep(BASE, last, label + " must return to base");
                } else {
                    var destination = outstanding.remove(leg.deliveryId());
                    assertNotNull(destination, label + " unexpected or repeated delivery");
                    assertWithinOneStep(new LngLat(destination.lng(), destination.lat()), last,
                            label + " must reach its destination");
                }
            }
            assertEquals(BASE, flight.getFirst(), "a route must start at the fixture base");
            assertNull(itinerary.deliveries().getLast().deliveryId(), "last leg must return to base");
            RouteChecks.assertClear("drone=" + itinerary.droneId(), flight, regions);
        }
        assertTrue(outstanding.isEmpty(), () -> "missing dispatches: " + outstanding.keySet());
    }

    private static void assertWithinOneStep(LngLat expected, LngLat actual, String message) {
        assertTrue(Math.hypot(expected.lng() - actual.lng(), expected.lat() - actual.lat()) < .00015,
                () -> message + ", expected near " + expected + ", actual " + actual);
    }
}
