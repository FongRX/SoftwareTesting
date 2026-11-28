package uk.ac.ed.acp.cw2.testing;

import uk.ac.ed.acp.cw2.dto.DroneDto;
import uk.ac.ed.acp.cw2.dto.DroneForServicePointDto;
import uk.ac.ed.acp.cw2.dto.MedDispatchRec;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public final class DispatchFixtures {
    public static final LocalDate MONDAY = LocalDate.of(2026, 11, 30);
    public static final LocalTime NOON = LocalTime.NOON;

    private DispatchFixtures() {}

    public static MedDispatchRec dispatch(int id, LocalDate date, LocalTime time, Double capacity,
                                          boolean cooling, boolean heating, Double budget, double lng, double lat) {
        return new MedDispatchRec(id, date, time,
                new MedDispatchRec.Requirements(capacity, cooling, heating, budget),
                new MedDispatchRec.Delivery(lng, lat));
    }

    public static DroneDto drone(String id, boolean cooling, boolean heating, double capacity, int maxMoves,
                                 double costPerMove) {
        return new DroneDto(id, id, new DroneDto.Capability(cooling, heating, capacity, maxMoves,
                costPerMove, 1.0, 1.0));
    }

    public static DroneForServicePointDto association(int baseId, String... droneIds) {
        var slot = new DroneForServicePointDto.DroneAvailability.AvailabilitySlot(
                DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(17, 0));
        var drones = java.util.Arrays.stream(droneIds)
                .map(id -> new DroneForServicePointDto.DroneAvailability(id, List.of(slot)))
                .toList();
        return new DroneForServicePointDto(baseId, drones);
    }
}
