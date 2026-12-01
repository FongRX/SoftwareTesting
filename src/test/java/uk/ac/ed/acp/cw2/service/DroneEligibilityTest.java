package uk.ac.ed.acp.cw2.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.ac.ed.acp.cw2.dto.MedDispatchRec;
import uk.ac.ed.acp.cw2.dto.ServicePointDto;

import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;
import static uk.ac.ed.acp.cw2.testing.DispatchFixtures.*;

@ExtendWith(MockitoExtension.class)
class DroneEligibilityTest {
    @Mock
    private IlpDataService referenceData;
    private DroneService service;

    @BeforeEach
    void createService() {
        service = new DroneService(referenceData, new GeometryService());
    }

    @ParameterizedTest(name = "cooling={0}, heating={1} => {2}")
    @CsvSource({
            "false, false, 'neither,cooling,heating,both'",
            "true,  false, 'cooling,both'",
            "false, true,  'heating,both'",
            "true,  true,  'both'"
    })
    void TemperatureDecisionTable(boolean cooling, boolean heating, String expectedIds) {
        when(referenceData.getDrones()).thenReturn(List.of(
                drone("neither", false, false, 5, 100, 0),
                drone("cooling", true, false, 5, 100, 0),
                drone("heating", false, true, 5, 100, 0),
                drone("both", true, true, 5, 100, 0)));
        when(referenceData.getDronesForServicePoints())
                .thenReturn(List.of(association(1, "neither", "cooling", "heating", "both")));
        assertEquals(List.of(expectedIds.split(",")), eligible(request(5.0, cooling, heating, NOON)));
    }

    @ParameterizedTest(name = "capacity {0} => {1}")
    @CsvSource({"4.99, true", "5.00, true", "5.01, false"})
    void IndividualCapacityBoundary(double capacity, boolean expected) {
        oneCoolingDrone();
        assertEligibility(expected, request(capacity, false, false, NOON));
    }

    @ParameterizedTest(name = "day offset={0}, time={1} => {2}")
    @CsvSource({
            "0, 08:59:59, false", "0, 09:00:00, true", "0, 12:00:00, true",
            "0, 17:00:00, true", "0, 17:00:01, false", "1, 12:00:00, false"
    })
    void AvailabilityBoundaries(int days, String time, boolean expected) {
        oneCoolingDrone();
        assertEligibility(expected, dispatch(7, MONDAY.plusDays(days), LocalTime.parse(time),
                5.0, false, false, null, 0, 0));
    }

    @Test
    void missingDateSkipsTimeWindow() {
        oneCoolingDrone();
        var afterClosing = LocalTime.of(18, 0);

        assertEligibility(false, dispatch(7, MONDAY, afterClosing, 1.0, true, false, null, 0, 0));
        assertEligibility(true, dispatch(7, null, afterClosing, 1.0, true, false, null, 0, 0));
    }

    @Test
    void missingTimeSkipsWeekdayCheck() {
        oneCoolingDrone();
        var tuesday = MONDAY.plusDays(1);

        assertEligibility(false, dispatch(7, tuesday, NOON, 1.0, true, false, null, 0, 0));
        assertEligibility(true, dispatch(7, tuesday, null, 1.0, true, false, null, 0, 0));
    }

    @ParameterizedTest(name = "temperature={0}, capacity={1}, availability={2} => {3}")
    @CsvSource({
            "true, true, true, true", "true, true, false, false",
            "true, false, true, false", "true, false, false, false",
            "false, true, true, false", "false, true, false, false",
            "false, false, true, false", "false, false, false, false"
    })
    void CombinedDecisionTable(boolean temperatureMet, boolean capacityMet, boolean available, boolean expected) {
        oneCoolingDrone();
        assertEligibility(expected, request(capacityMet ? 5.0 : 5.01, true, !temperatureMet,
                available ? NOON : LocalTime.of(18, 0)));
    }

    @Test
    void DroneWithNoAvailabilityAssociationIsIneligible() {
        when(referenceData.getDrones()).thenReturn(List.of(drone("cooling", true, false, 5, 100, 0)));
        when(referenceData.getDronesForServicePoints()).thenReturn(List.of(association(1, "another-drone")));
        assertEligibility(false, request(1.0, true, false, NOON));
    }

    @ParameterizedTest(name = "aggregate load 2.0 + {0} => {1}")
    @CsvSource({"2.99, true", "3.00, true", "3.01, false"})
    void AggregateCapacityAndOrderIndependence(double secondLoad, boolean expected) {
        oneCoolingDrone();
        var first = request(2.0, true, false, NOON);
        var second = dispatch(8, MONDAY, NOON.plusHours(1), secondLoad, true, false, null, 0, 0);
        List<String> expectedIds = expected ? List.of("cooling") : List.of();
        assertAll(
                () -> assertEquals(expectedIds, service.queryAvailableDrones(List.of(first, second))),
                () -> assertEquals(expectedIds, service.queryAvailableDrones(List.of(second, first))),
                () -> assertEquals(List.of("cooling"), service.queryAvailableDrones(List.of(first))),
                () -> assertEquals(List.of("cooling"), service.queryAvailableDrones(List.of(second))));
    }

    @Test
    void BatchMustMeetEverySchedule() {
        oneCoolingDrone();
        var first = request(2.0, true, false, NOON);
        var second = dispatch(8, MONDAY.plusDays(1), NOON, 1.0, true, false, null, 0, 0);
        assertEquals(List.of(), service.queryAvailableDrones(List.of(first, second)));
    }

    @ParameterizedTest(name = "budget={0} => {1}")
    @CsvSource({"1.99, false", "2.00, true", "2.01, true"})
    void BudgetBoundaryAtTwoFixedCharges(double budget, boolean expected) {
        oneCoolingDrone();
        when(referenceData.getServicePoints())
                .thenReturn(List.of(new ServicePointDto(1, "base", new ServicePointDto.LngLatAlt(0.0, 0.0, 0.0))));
        assertEligibility(expected, dispatch(7, MONDAY, NOON, 1.0, true, false, budget, .0002, 0));
    }

    @ParameterizedTest(name = "invalid capacity={0}")
    @NullSource
    @ValueSource(doubles = {-0.01, -5.0, Double.NaN, Double.POSITIVE_INFINITY})
    void InvalidCapacityMustNotProduceAnEligibleDrone(Double capacity) {
        var dispatch = request(capacity, true, false, NOON);
        assertEquals(List.of(), assertDoesNotThrow(() -> eligible(dispatch), () -> "dispatch=" + dispatch));
        assertEquals(List.of(), service.queryAvailableDronesNoCapacity(List.of(dispatch)));
    }

    @Test
    void aBudgetCannotMakeAnUnreachableDeliveryEligible() {
        oneCoolingDrone();
        when(referenceData.getServicePoints())
                .thenReturn(List.of(new ServicePointDto(1, "base", new ServicePointDto.LngLatAlt(0.0, 0.0, 0.0))));

        assertEligibility(false, dispatch(7, MONDAY, NOON, 1.0, true, false, 10.0, .1, 0));
    }

    private void oneCoolingDrone() {
        when(referenceData.getDrones()).thenReturn(List.of(drone("cooling", true, false, 5, 100, 0)));
        when(referenceData.getDronesForServicePoints()).thenReturn(List.of(association(1, "cooling")));
    }

    private MedDispatchRec request(Double capacity, boolean cooling, boolean heating, LocalTime time) {
        return dispatch(7, MONDAY, time, capacity, cooling, heating, null, 0, 0);
    }

    private List<String> eligible(MedDispatchRec dispatch) {
        return service.queryAvailableDrones(List.of(dispatch));
    }

    private void assertEligibility(boolean expected, MedDispatchRec dispatch) {
        assertEquals(expected ? List.of("cooling") : List.of(), eligible(dispatch),
                () -> "drone=cooling, dispatch=" + dispatch);
    }
}
