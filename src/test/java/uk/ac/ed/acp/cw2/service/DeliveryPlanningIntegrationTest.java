package uk.ac.ed.acp.cw2.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import uk.ac.ed.acp.cw2.dto.CalcDeliveryPathResponse;
import uk.ac.ed.acp.cw2.dto.MedDispatchRec;
import uk.ac.ed.acp.cw2.testing.PlannerWorkloads;
import uk.ac.ed.acp.cw2.testing.ReferenceFixtures;

import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;
import static uk.ac.ed.acp.cw2.testing.DispatchFixtures.*;
import static uk.ac.ed.acp.cw2.testing.PlanChecks.*;
import static uk.ac.ed.acp.cw2.testing.RouteChecks.rectangle;

class DeliveryPlanningIntegrationTest {
    @Test
    @DisplayName("Row 4 - Feasible plan (no budget cap)")
    void row4FeasiblePlan() throws IOException {
        var data = ReferenceFixtures.mockData();
        var dispatches = ReferenceFixtures.singleDelivery();
        var result = planner(data).calcDeliveryPath(dispatches);
        assertSingleFixturePlan(result, ReferenceFixtures.regions(), dispatches.getFirst());
    }

    @Test
    @DisplayName("Row 3 - Budget unsatisfied (maxCost = 0)")
    void row3BudgetUnsatisfied() throws IOException {
        var service = planner(ReferenceFixtures.mockData());
        var dispatches = ReferenceFixtures.singleDelivery();
        var original = dispatches.getFirst();
        var uncappedPlan = service.calcDeliveryPath(dispatches);
        assertSingleFixturePlan(uncappedPlan, ReferenceFixtures.regions(), original);
        assertTrue(uncappedPlan.totalCost() > 0.0);

        var requirements = original.requirements();
        var zeroBudget = new MedDispatchRec(original.id(), original.date(), original.time(),
                new MedDispatchRec.Requirements(requirements.capacity(), requirements.cooling(),
                        requirements.heating(), 0.0),
                original.delivery());

        var plan = service.calcDeliveryPath(List.of(zeroBudget));
        assertTrue(plan.dronePaths().isEmpty(), "zero budget should produce no plan");
        assertEquals(0, plan.totalMoves());
        assertEquals(0.0, plan.totalCost());
    }

    @Test
    @DisplayName("Route safety - Restricted-area crossing")
    void avoidsSegmentCrossing() throws IOException {
        var data = ReferenceFixtures.mockData();
        var areas = List.of(rectangle(91, .00004, -.00003, .00009, .00003));
        when(data.getRestrictedAreas()).thenReturn(areas);
        var dispatches = ReferenceFixtures.singleDelivery();
        assertCompletedSafely(planner(data).calcDeliveryPath(dispatches), dispatches, areas);
    }

    @Test
    @DisplayName("Route safety - Return leg continuity")
    void joinsLegsAtArrival() throws IOException {
        var data = ReferenceFixtures.mockData();
        var areas = List.of(rectangle(91, .00017, -.00002, .00019, .00002));
        when(data.getRestrictedAreas()).thenReturn(areas);
        var dispatches = ReferenceFixtures.singleDelivery();

        var plan = planner(data).calcDeliveryPath(dispatches);
        assertCompletedSafely(plan, dispatches, areas);
        var legs = plan.dronePaths().getFirst().deliveries();
        assertEquals(legs.getFirst().flightPath().getLast(), legs.getLast().flightPath().getFirst());
    }

    @ParameterizedTest(name = "Row {2} - Move limit {0}, feasible={1}")
    @CsvSource({"6, true, 4", "5, true, 4", "4, false, 2"})
    void checksMoveLimit(int maxMoves, boolean feasible, int decisionTableRow) throws IOException {
        var data = ReferenceFixtures.mockData();
        when(data.getDrones()).thenReturn(List.of(drone("cooler", true, false, 5, maxMoves, .5)));
        var dispatches = ReferenceFixtures.singleDelivery();
        var result = planner(data).calcDeliveryPath(dispatches);
        if (feasible) {
            assertTrue(result.totalMoves() <= maxMoves,
                    () -> "move limit=" + maxMoves + ", planned moves=" + result.totalMoves());
            assertSingleFixturePlan(result, ReferenceFixtures.regions(), dispatches.getFirst());
        } else {
            assertEquals(List.of(), deliveredIds(result), "delivery was assigned beyond the movement limit");
        }
    }

    @Test
    @DisplayName("Allocation - Split trips when combined load exceeds capacity")
    void splitsLoadsAcrossTrips() throws IOException {
        var data = ReferenceFixtures.mockData();
        var early = dispatch(17, MONDAY, NOON, 3.0, true, false, null, .0002, 0);
        var late = dispatch(18, MONDAY, NOON.plusHours(1), 3.0, true, false, null, .0002, 0);
        var plan = planner(data).calcDeliveryPath(List.of(late, early));

        assertEquals(List.of(17, 18), deliveredIds(plan), "scheduled time should determine the order");
        assertEquals(1, plan.dronePaths().size());
        assertEquals("cooler", plan.dronePaths().getFirst().droneId());
        assertEquals(2, plan.dronePaths().getFirst().deliveries().stream()
                .filter(leg -> leg.deliveryId() == null).count());
        assertEquals(10, plan.totalMoves());
        assertEquals(9.0, plan.totalCost(), 1e-9);
        assertCompletedSafely(plan, List.of(early, late), ReferenceFixtures.regions());
    }

    @Test
    @DisplayName("Allocation - Separate cooling and heating drones")
    void assignsCoolingAndHeatingDrones() throws IOException {
        var data = ReferenceFixtures.mockData();
        var dispatches = List.of(
                dispatch(17, MONDAY, NOON, 1.0, true, false, null, .0002, 0),
                dispatch(18, MONDAY, NOON.plusHours(1), 1.0, true, false, null, .0002, 0),
                dispatch(19, MONDAY, NOON.plusHours(2), 1.0, false, true, null, .0002, 0));
        var plan = assertDoesNotThrow(() -> planner(data).calcDeliveryPath(dispatches));
        var assignments = plan.dronePaths().stream().collect(Collectors.toMap(
                CalcDeliveryPathResponse.DronePathDto::droneId,
                route -> route.deliveries().stream().filter(leg -> leg.deliveryId() != null)
                        .map(CalcDeliveryPathResponse.DeliveryDto::deliveryId).collect(Collectors.toSet())));
        assertEquals(java.util.Map.of("cooler", Set.of(17, 18), "heater", Set.of(19)), assignments);
        assertCompletedSafely(plan, dispatches, ReferenceFixtures.regions());
    }

    @Test
    @DisplayName("Row 1 - No eligible drone")
    void row1NoEligibleDrone() throws IOException {
        var plan = planner(ReferenceFixtures.mockData()).calcDeliveryPath(
                List.of(dispatch(20, MONDAY.plusDays(1), NOON, 1.0, true, false, null, .0002, 0)));
        assertEquals(List.of(), deliveredIds(plan));
    }

    @Test
    @DisplayName("Route safety - Three-obstacle workload")
    void completesObstacleWorkload() throws IOException {
        var workload = PlannerWorkloads.withObstacles();
        var data = ReferenceFixtures.mockData();
        when(data.getRestrictedAreas()).thenReturn(workload.regions());

        var plan = planner(data).calcDeliveryPath(workload.dispatches());

        assertCompletedSafely(plan, workload.dispatches(), workload.regions());
    }

    @Test
    @DisplayName("Row 2 - Flight path unsatisfied (out of range)")
    void row2FlightPathUnsatisfied() throws IOException {
        var workload = PlannerWorkloads.outOfRange();
        var data = ReferenceFixtures.mockData();
        when(data.getRestrictedAreas()).thenReturn(workload.regions());

        var plan = planner(data).calcDeliveryPath(workload.dispatches());

        assertTrue(plan.dronePaths().isEmpty(),
                () -> "out-of-range dispatch must be unassigned, got delivery IDs " + deliveredIds(plan));
        assertEquals(0, plan.totalMoves());
        assertEquals(0.0, plan.totalCost());
    }

    private static DeliveryService planner(IlpDataService data) {
        var geometry = new GeometryService();
        return new DeliveryService(data, new DroneService(data, geometry), geometry);
    }

    private static List<Integer> deliveredIds(CalcDeliveryPathResponse plan) {
        return plan.dronePaths().stream().flatMap(drone -> drone.deliveries().stream())
                .map(CalcDeliveryPathResponse.DeliveryDto::deliveryId)
                .filter(java.util.Objects::nonNull).toList();
    }
}
