package uk.ac.ed.acp.cw2.service;

import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import uk.ac.ed.acp.cw2.data.DailyFlightSlot;
import uk.ac.ed.acp.cw2.data.LngLat;
import uk.ac.ed.acp.cw2.dto.CalcDeliveryPathResponse;
import uk.ac.ed.acp.cw2.dto.DeliveryPlanResult;
import uk.ac.ed.acp.cw2.dto.MedDispatchRec;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;


@Service
public class WeatherService {
    private static final DateTimeFormatter ISO_DATETIME = DateTimeFormatter.ISO_LOCAL_DATE_TIME;
    private static final DateTimeFormatter ISO_DATE = DateTimeFormatter.ISO_LOCAL_DATE;
    private static final DateTimeFormatter ISO_TIME = DateTimeFormatter.ofPattern("HH:mm");
    private final DeliveryService deliveryService;
    private final RestTemplate rest = new RestTemplate();
    private final DroneService droneService;
    private static final double LATITUDE = 55.944;   // Edinburgh
    private static final double LONGITUDE = -3.188;

    public WeatherService(DroneService droneService, DeliveryService deliveryService) {
        this.droneService = droneService;
        this.deliveryService = deliveryService;
    }

    public List<DailyFlightSlot> getWeeklyFlightPlan() {

        // Retrieve weather data for 1 week
        Map<String, Object> hourly = getWeatherData(7);
        List<String> times = (List<String>) hourly.get("time");
        List<Number> temps = (List<Number>) hourly.get("temperature_2m");
        List<Number> winds = (List<Number>) hourly.get("wind_speed_10m");
        List<Number> precipitations = (List<Number>) hourly.get("precipitation");

        Map<String, List<DailyFlightSlot.FlightSlot>> byDate = new LinkedHashMap<>();

        for (int i = 0; i < times.size(); i++) {
            String time = times.get(i);                  // "2025-11-23T15:00"
            String date = time.split("T")[0];            // "2025-11-23"
            double temp = temps.get(i).doubleValue();
            double wind = winds.get(i).doubleValue();
            double rain = precipitations.get(i).doubleValue();

            String level = classifyLevel(wind, rain);
            String label = switch (level) {
                case "good" -> "Good to fly";
                case "caution" -> "Fly with caution";
                default -> "Not recommended";
            };

            DailyFlightSlot.FlightSlot slot = new DailyFlightSlot.FlightSlot(time, label, level, temp, wind, rain);

            byDate.computeIfAbsent(date, d -> new ArrayList<>())
                    .add(slot);
        }

        List<DailyFlightSlot> days = byDate.entrySet().stream()
                .map(e -> new DailyFlightSlot(e.getKey(), e.getValue()))
                .toList();

        return days;
    }

    // simple thresholds – tweak as you like
    private String classifyLevel(double windSpeed, double precipitation) {
        if (precipitation > 1.5 || windSpeed > 25) {
            return "bad";
        }
        if (precipitation > 0.2 || windSpeed > 15) {
            return "caution";
        }
        return "good";
    }

    // get hourly weather data (for ? days)
    public Map<String, Object> getWeatherData(int numOfDays) {
        String url = "https://api.open-meteo.com/v1/forecast"
                + "?latitude=" + LATITUDE
                + "&longitude=" + LONGITUDE
                + "&hourly=temperature_2m,precipitation,wind_speed_10m"
                + "&forecast_days=" + numOfDays
                + "&timezone=GMT";

        Map<String, Object> rawData = rest.getForObject(url, Map.class);

        if (rawData == null || !rawData.containsKey("hourly")) {
            throw new IllegalStateException("Weather API returned invalid data");
        }
        return (Map<String, Object>) rawData.get("hourly");
    }

    // Query drones that can fly this request if it happens at the given slot time.
    public List<String> queryDronesForSlot(MedDispatchRec original, SlotWithDateTime slot) {

        // Build a temporary MedDispatchRec with the slot's date/time
        var adjusted = new MedDispatchRec(
                original.id(),
                slot.dateTime().toLocalDate(),
                slot.dateTime().toLocalTime(),
                original.requirements(),
                original.delivery()
        );

        return droneService.queryAvailableDronesNoCapacity(List.of(adjusted));
    }
    private record DroneAndSlot(String droneId, SlotWithDateTime slot) {}

    private Optional<DroneAndSlot> chooseBestDroneAndSlot(MedDispatchRec req, List<SlotWithDateTime> allSlots) {

        // ----- deadline handling -----
        LocalDateTime deadline = null;
        if (req.date() != null && req.time() != null) {
            deadline = LocalDateTime.of(req.date(), req.time());
        }
        LocalDateTime finalDeadline = deadline;

        // Earliest slot is "next full hour"
        LocalDateTime now = LocalDateTime.now(ZoneId.of("GMT"));
        LocalDateTime earliest = now.plusHours(1).truncatedTo(ChronoUnit.HOURS);

        boolean urgent = Boolean.TRUE.equals(req.requirements().urgent());
        boolean hasDeadline = deadline != null;

        // filter weather slots
        List<SlotWithDateTime> candidateSlots = allSlots.stream()
                .filter(s -> !s.dateTime().isBefore(earliest))
                .filter(s -> finalDeadline == null || !s.dateTime().isAfter(finalDeadline))
                .filter(s -> !"bad".equals(s.level()))
                .filter(s -> {
                    if (!urgent && !hasDeadline) {
                        return "good".equals(s.level());
                    }
                    // urgent OR deadline → good or caution
                    return "good".equals(s.level()) || "caution".equals(s.level());
                })
                .sorted(Comparator.comparing(SlotWithDateTime::dateTime))
                .toList();

        if (candidateSlots.isEmpty()) {
            return Optional.empty();    // all bad weather
        }

        // integrate drones
        for (SlotWithDateTime slot : candidateSlots) {
            List<String> drones = queryDronesForSlot(req, slot);
            if (drones.isEmpty()) {
                continue;  // no drone available at this time
            }
            String chosenDrone = drones.getFirst();

            return Optional.of(new DroneAndSlot(chosenDrone, slot));
        }

        return Optional.of(new DroneAndSlot(null, candidateSlots.getFirst()));   // no compatible drone
    }

    public DeliveryPlanResult planDeliveries(List<MedDispatchRec> requests) {

        List<SlotWithDateTime> allSlots = flattenSlots(getWeeklyFlightPlan());
        List<DeliveryPlanResult.PlannedDelivery> planned = new ArrayList<>();
        double totalCost = 0;

        for (MedDispatchRec req : requests) {
            Optional<DroneAndSlot> droneAndSlot = chooseBestDroneAndSlot(req, allSlots);
            String droneId;
            try {
                droneId = droneAndSlot.get().droneId();
            } catch (Exception e) {
                droneId = null;
            }
            SlotWithDateTime chosen;
            try {
                chosen = droneAndSlot.get().slot();;
            } catch (Exception e) {
                chosen = null;
            }

            // ---------- CASE 1: NO COMPATIBLE DRONE ----------
            if (droneId == null && chosen != null) {
                planned.add(new DeliveryPlanResult.PlannedDelivery(
                        req.id(),
                        null,           // no drone
                        null, null,     // no time slot
                        null,           // no weather level
                        "No compatible drone could be found within capacity/cost limits. " +
                                "Please review the request or arrange delivery via a nearby pharmacy or manual courier."
                ));
                continue;
            }

            // ---------- CASE 2: ALL BAD WEATHER ----------
            if (chosen == null) {
                String msg = (req.date() != null && req.time() != null)
                        ? "Weather is unsafe for any delivery before the requested date/time. " +
                        "If this delivery is urgent, please contact the hospital pharmacy or clinical team " +
                        "to arrange an alternative transport option."
                        : "Weather is unsafe for all available slots in the next 7 days. " +
                        "For urgent medications, please visit the nearest pharmacy or hospital, " +
                        "or contact support to request a manual delivery.";

                planned.add(new DeliveryPlanResult.PlannedDelivery(
                        req.id(),
                        null,        // we *do* know a compatible drone
                        null, null,     // but no concrete time slot
                        null,
                        msg
                ));
                continue;
            }

            // ---------- CASE 3: SUCCESS ----------
            String msg;
            if ("caution".equals(chosen.level())) {
                msg = String.format(
                        "Delivery scheduled in a caution slot (wind %.1f km/h, rain %.2f mm).",
                        chosen.windSpeed(), chosen.precipitation()
                );
            } else if ("good".equals(chosen.level())) {
                msg = "Delivery scheduled in a good slot.";
            } else {
                msg = "Delivery scheduled.";
            }

            planned.add(new DeliveryPlanResult.PlannedDelivery(
                    req.id(),
                    droneId,
                    chosen.dateStr(),
                    chosen.timeStr(),
                    chosen.level(),
                    msg
            ));
            DeliveryService.DeliveryCalculationResult pathResult = deliveryService.splitDeliveries(droneId, List.of(req));
            totalCost += pathResult.totalCost();
        }


        return new DeliveryPlanResult(
                totalCost,
                planned
        );
    }


    // Slot with parsed LocalDateTime + fields needed for UI
    public record SlotWithDateTime(
            LocalDateTime dateTime,
            String dateStr,
            String timeStr,
            String level,
            String label,
            double windSpeed,
            double precipitation
    ) {}

    private List<SlotWithDateTime> flattenSlots(List<DailyFlightSlot> days) {

        return days.stream()
                .flatMap(d -> d.slots().stream())
                .map(slot -> {
                    LocalDateTime dt = LocalDateTime.parse(slot.time(), ISO_DATETIME);
                    String dateStr = dt.toLocalDate().format(ISO_DATE);
                    String timeStr = dt.toLocalTime().format(ISO_TIME);

                    return new SlotWithDateTime(
                            dt,
                            dateStr,
                            timeStr,
                            slot.level(),
                            slot.label(),
                            slot.windSpeed(),
                            slot.precipitation()
                    );
                })
                .sorted(Comparator.comparing(s -> s.dateTime))
                .collect(Collectors.toList());
    }
}