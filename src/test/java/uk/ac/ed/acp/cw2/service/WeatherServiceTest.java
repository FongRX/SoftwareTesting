package uk.ac.ed.acp.cw2.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import uk.ac.ed.acp.cw2.data.DailyFlightSlot;
import uk.ac.ed.acp.cw2.dto.CalcDeliveryPathResponse;
import uk.ac.ed.acp.cw2.dto.DeliveryPlanResult;
import uk.ac.ed.acp.cw2.dto.MedDispatchRec;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

class WeatherServiceTest {

    private DeliveryService deliveryService;
    private DroneService droneService;
    private WeatherService weatherService;

    @BeforeEach
    void setUp() {
        deliveryService = Mockito.mock(DeliveryService.class);
        droneService = Mockito.mock(DroneService.class);
        // replace live weather data with fake data
        weatherService = new WeatherService(droneService, deliveryService) {
            @Override
            public Map<String, Object> getWeatherData(int numOfDays) {
                return fakeHourlyData();
            }
        };

        // simple path response: drone 1 delivers deliveryId=1
        CalcDeliveryPathResponse.DeliveryDto leg =
                new CalcDeliveryPathResponse.DeliveryDto(1, List.of());
        CalcDeliveryPathResponse.DronePathDto path =
                new CalcDeliveryPathResponse.DronePathDto("1", List.of(leg));
        CalcDeliveryPathResponse pathResponse =
                new CalcDeliveryPathResponse(10.0, 100, List.of(path));

        when(deliveryService.calcDeliveryPath(anyList())).thenReturn(pathResponse);
    }

    /**
     * Fake open-meteo style hourly data:
     *  - 2025-12-30T10:00: caution (higher wind)
     *  - 2025-12-30T11:00: good (low wind, low rain)
     *  - 2025-12-30T12:00: bad (storm)
     */
    private Map<String, Object> fakeHourlyData() {
        return Map.of(
                "time", List.of(
                        "2025-12-30T10:00",
                        "2025-12-30T11:00",
                        "2025-12-30T12:00"
                ),
                "temperature_2m", List.of(5.0, 5.5, 6.0),
                "wind_speed_10m", List.of(
                        18.0,  // caution
                        5.0,   // good
                        30.0   // bad
                ),
                "precipitation", List.of(
                        0.1,   // caution -> wind
                        0.0,   // good
                        2.0    // bad
                )
        );
    }
    /**
     * Fake open-meteo style hourly data:
     *  - 2025-12-30T10:00: bad
     *  - 2025-12-30T11:00: bad
     *  - 2025-12-30T12:00: bad
     */
    private Map<String, Object> fakeBadHourlyData() {
        return Map.of(
                "time", List.of(
                        "2025-12-30T10:00",
                        "2025-12-30T11:00",
                        "2025-12-30T12:00"
                ),
                "temperature_2m", List.of(5.0, 5.5, 6.0),
                "wind_speed_10m", List.of(
                        30.0,   // bad
                        30.0,   // bad
                        30.0   // bad
                ),
                "precipitation", List.of(
                        2.0,    // bad
                        2.0,    // bad
                        2.0    // bad
                )
        );
    }
    @Test
    @DisplayName("check weather classifying")
    void weeklyFlightPlan_buildsSlotsWithCorrectLevels() {
        List<DailyFlightSlot> days = weatherService.getWeeklyFlightPlan();
        assertEquals(1, days.size());

        DailyFlightSlot day = days.get(0);
        assertEquals("2025-12-30", day.date());
        assertEquals(3, day.slots().size());

        assertEquals("caution",    day.slots().get(0).level());
        assertEquals("good", day.slots().get(1).level());
        assertEquals("bad",     day.slots().get(2).level());
    }

    @Test
    @DisplayName("planDeliveries: Good -> No urgent")
    void planDeliveries_nonUrgentPrefersGoodSlots() {
        // Force drones to always return ["1"]
        when(droneService.queryAvailableDronesNoCapacity(anyList()))
                .thenReturn(List.of("1"));

        // Override splitDeliveries to return null list and 0/0
        when(deliveryService.splitDeliveries(anyString(), anyList()))
                .thenReturn(new DeliveryService.DeliveryCalculationResult(null, 0, 0.0));

        // Non-urgent, no deadline
        MedDispatchRec req = new MedDispatchRec(
                1,
                null,                // date
                null,                // time
                new MedDispatchRec.Requirements(1.0, false, false, null, false),
                new MedDispatchRec.Delivery(-3.18625, 55.94488)
        );

        DeliveryPlanResult result = weatherService.planDeliveries(List.of(req));
        assertEquals(1, result.deliveries().size());

        DeliveryPlanResult.PlannedDelivery pd = result.deliveries().get(0);
        assertEquals("1", pd.droneId());
        assertEquals("2025-12-30", pd.date());
        assertEquals("11:00", pd.time());          // "good" slot
        assertEquals("good", pd.weatherLevel());
    }

    @Test
    @DisplayName("planDeliveries: Caution -> Choose closest (non-bad) weather slot")
    void planDeliveries_urgentAllowsCautionSlots() {
        // Force drones to always return ["1"]
        when(droneService.queryAvailableDronesNoCapacity(anyList()))
                .thenReturn(List.of("1"));

        // Override splitDeliveries to return null list and 0/0
        when(deliveryService.splitDeliveries(anyString(), anyList()))
                .thenReturn(new DeliveryService.DeliveryCalculationResult(null, 0, 0.0));

        MedDispatchRec req = new MedDispatchRec(
                1,
                null,
                null,
                new MedDispatchRec.Requirements(1.0, false, false, null, true), // urgent = true
                new MedDispatchRec.Delivery(-3.18625, 55.94488)
        );

        DeliveryPlanResult result = weatherService.planDeliveries(List.of(req));
        DeliveryPlanResult.PlannedDelivery pd = result.deliveries().get(0);

        assertEquals("1", pd.droneId());
        assertEquals("2025-12-30", pd.date());
        assertEquals("10:00", pd.time());          // "caution" slot
        assertNotEquals("bad", pd.weatherLevel());
    }

    @Test
    @DisplayName("planDeliveries: Failed -> All bad weather slots")
    void planDeliveries_failedBadWeather() {
        weatherService = new WeatherService(droneService, deliveryService) {
            @Override
            public Map<String, Object> getWeatherData(int numOfDays) {
                return fakeBadHourlyData();
            }
        };

        MedDispatchRec req = new MedDispatchRec(
                1,
                null,
                null,
                new MedDispatchRec.Requirements(1.0, false, false, null, true), // urgent = true
                new MedDispatchRec.Delivery(-3.18625, 55.94488)
        );

        DeliveryPlanResult result = weatherService.planDeliveries(List.of(req));
        DeliveryPlanResult.PlannedDelivery pd = result.deliveries().get(0);

        assertEquals("Weather is unsafe for all available slots in the next 7 days. For urgent medications, please visit the " +
                "nearest pharmacy or hospital, or contact support to request a manual delivery.", pd.message());
    }

    @Test
    @DisplayName("planDeliveries: Failed -> No compatible drone")
    void planDeliveries_failedNoDrone() {
        MedDispatchRec req = new MedDispatchRec(
                101,
                null,
                null,
                new MedDispatchRec.Requirements(200.0, false, false, null, true),
                new MedDispatchRec.Delivery(-3.18625, 55.94488)
        );

        DeliveryPlanResult result = weatherService.planDeliveries(List.of(req));
        DeliveryPlanResult.PlannedDelivery pd = result.deliveries().get(0);

        assertEquals("No compatible drone could be found within capacity/cost limits. Please review the " +
                "request or arrange delivery via a nearby pharmacy or manual courier.", pd.message());
    }
}
