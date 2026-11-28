package uk.ac.ed.acp.cw2.service;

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
    void eligibleDroneDeliversAndReturnsWithExpectedCost() throws IOException {
        var data = ReferenceFixtures.mockData();
        var dispatches = ReferenceFixtures.singleDelivery();
        var result = planner(data).calcDeliveryPath(dispatches);
        assertSingleFixturePlan(result, ReferenceFixtures.regions(), dispatches.getFirst());
    }

    @Test
    void completePlanAvoidsAnObstacleBetweenAdjacentWaypoints() throws IOException {
        var data = ReferenceFixtures.mockData();
        var areas = List.of(rectangle(91, .00004, -.00003, .00009, .00003));
        when(data.getRestrictedAreas()).thenReturn(areas);
        var dispatches = ReferenceFixtures.singleDelivery();
        assertCompletedSafely(planner(data).calcDeliveryPath(dispatches), dispatches, areas);
    }

    @Test
    void returnLegStartsAtTheActualArrivalWaypoint() throws IOException {
        var data = ReferenceFixtures.mockData();
        var areas = List.of(rectangle(91, .00017, -.00002, .00019, .00002));
        when(data.getRestrictedAreas()).thenReturn(areas);
        var dispatches = ReferenceFixtures.singleDelivery();

        var plan = planner(data).calcDeliveryPath(dispatches);
        assertCompletedSafely(plan, dispatches, areas);
        var legs = plan.dronePaths().getFirst().deliveries();
        assertEquals(legs.getFirst().flightPath().getLast(), legs.getLast().flightPath().getFirst());
    }

    @ParameterizedTest(name = "max moves={0}, feasible={1}")
    @CsvSource({"6, true", "5, true", "4, false"})
    void movementLimitMakesPlanFeasibleOrInfeasible(int maxMoves, boolean feasible) throws IOException {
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
    void plansSeparateTripsWhenTwoIndividuallyEligibleLoadsExceedSharedCapacity() throws IOException {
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
    void assignsEachDispatchWhenNoSingleDroneCanMeetBothTemperatureRequirements() throws IOException {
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
    void noAssignmentWhenNoDroneMeetsSchedule() throws IOException {
        var plan = planner(ReferenceFixtures.mockData()).calcDeliveryPath(
                List.of(dispatch(20, MONDAY.plusDays(1), NOON, 1.0, true, false, null, .0002, 0)));
        assertEquals(List.of(), deliveredIds(plan));
    }

    @Test
    void obstacleWorkloadCompletesAllDispatchesWithoutCrossingRestrictedAreas() throws IOException {
        var workload = PlannerWorkloads.withObstacles();
        var data = ReferenceFixtures.mockData();
        when(data.getRestrictedAreas()).thenReturn(workload.regions());

        var plan = planner(data).calcDeliveryPath(workload.dispatches());

        assertCompletedSafely(plan, workload.dispatches(), workload.regions());
    }

    @Test
    void outOfRangeWorkloadProducesNoDeliveryPlan() throws IOException {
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
