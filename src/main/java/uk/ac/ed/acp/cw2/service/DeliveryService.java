package uk.ac.ed.acp.cw2.service;

import org.springframework.stereotype.Service;
import uk.ac.ed.acp.cw2.data.LngLat;
import uk.ac.ed.acp.cw2.dto.*;

import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class DeliveryService {

    private final IlpDataService ilpDataService;
    private final GeometryService geometryService;
    private final DroneService droneService;
    public DeliveryService(IlpDataService ilpDataService, DroneService droneService, GeometryService geometryService) {
        this.ilpDataService = ilpDataService;
        this.geometryService = geometryService;
        this.droneService = droneService;
    }
    public CalcDeliveryPathResponse calcDeliveryPath(List<MedDispatchRec> medDispatchRecs) {
        if (medDispatchRecs == null || medDispatchRecs.isEmpty()) {
            return new CalcDeliveryPathResponse(0.0, 0, List.of());
        }

        validateUniqueDispatchIds(medDispatchRecs);

        double totalCost = 0;
        int totalMoves = 0;
        List<CalcDeliveryPathResponse.DronePathDto> dronePaths = new ArrayList<>();

        // === Allocating drone(s) ===
        // group medDispatchRec by date
        Map<LocalDate, List<MedDispatchRec>> groupedByDate = groupByDate(medDispatchRecs);

        // Plan by each date
        for (var entry : groupedByDate.entrySet()) {
            List<MedDispatchRec> dayRecs = entry.getValue();
            List<String> candidateDroneIds = droneService.queryAvailableDronesNoCapacity(dayRecs);

            // If no single drone can satisfy all medDispatchRec
            if (candidateDroneIds.isEmpty()) {
                Map<String, List<MedDispatchRec>> droneRecs = new HashMap<>();

                // build a mapping of drone id -> list of medDispatchRec
                for (MedDispatchRec rec : dayRecs) {
                    LngLat destination = new LngLat(rec.delivery().lng(), rec.delivery().lat());
                    List<String> availableDrones = droneService.queryAvailableDronesNoCapacity(List.of(rec));

                    if (!availableDrones.isEmpty()){
                        String droneIdForRec = droneService.sortByServicePointDistance(availableDrones, destination).getFirst();
                        droneRecs.computeIfAbsent(droneIdForRec, id -> new ArrayList<>()).add(rec);
                    }
                }
                for (var map : droneRecs.entrySet()) {
                    String droneId = map.getKey();
                    DeliveryCalculationResult deliveries = splitDeliveries(droneId, map.getValue());
                    if (deliveries.deliveries().isEmpty()) {
                        continue;
                    }
                    dronePaths.add(new CalcDeliveryPathResponse.DronePathDto(droneId, deliveries.deliveries()));
                    totalMoves += deliveries.totalMoves();
                    totalCost += deliveries.totalCost();
                }
            } else{
                String droneId = candidateDroneIds.getFirst();
                DeliveryCalculationResult deliveries = splitDeliveries(droneId, dayRecs);
                if (deliveries.deliveries().isEmpty()) {
                    continue;
                }
                dronePaths.add(new CalcDeliveryPathResponse.DronePathDto(droneId, deliveries.deliveries()));
                totalMoves += deliveries.totalMoves();
                totalCost += deliveries.totalCost();
            }
        }
        return new CalcDeliveryPathResponse(totalCost, totalMoves, dronePaths);
    }

    private void validateUniqueDispatchIds(List<MedDispatchRec> dispatches) {
        Set<Integer> seen = new HashSet<>();
        for (MedDispatchRec dispatch : dispatches) {
            Integer id = dispatch.id();
            if (id != null && !seen.add(id)) {
                throw new DuplicateDispatchIdException(id);
            }
        }
    }

    public static final class DuplicateDispatchIdException extends IllegalArgumentException {
        private DuplicateDispatchIdException(int id) {
            super("Duplicate dispatch ID: " + id + ". Each dispatch must have a unique ID.");
        }
    }

    private DeliveryCalculationResult splitDeliveries(String droneId, List<MedDispatchRec> dispatches) {
        DroneDto drone = droneService.findDroneDetailsById(droneId).orElse(null);
        LngLat servicePoint = droneService.findServicePointLocationForDrone(droneId);
        if (drone == null || servicePoint == null) {
            return new DeliveryCalculationResult(List.of(), 0, 0.0);
        }

        List<ArrayList<LngLat>> restrictedRegions = ilpDataService.getRestrictedAreas()
                .stream().map(RestrictedAreaDto::vertices).toList();
        DroneDto.Capability capability = drone.capability();
        List<CalcDeliveryPathResponse.DeliveryDto> deliveries = new ArrayList<>();
        int totalMoves = 0;
        int trips = 0;
        LngLat currentLocation = servicePoint;
        List<LngLat> returnPath = List.of();
        int currentMoves = 0;
        double currentCapacity = 0.0;

        for (MedDispatchRec dispatch : dispatches) {
            LngLat destination = new LngLat(dispatch.delivery().lng(), dispatch.delivery().lat());
            double capacity = dispatch.requirements().capacity();

            Optional<PlannedDelivery> planned = currentCapacity + capacity <= capability.capacity()
                    ? planDelivery(currentLocation, destination, servicePoint, restrictedRegions,
                            capability.maxMoves() - currentMoves)
                    : Optional.empty();

            if (planned.isEmpty() && !returnPath.isEmpty() && capacity <= capability.capacity()) {
                // Try a fresh trip from the actual end of the previous return leg.
                planned = planDelivery(returnPath.getLast(), destination, servicePoint,
                        restrictedRegions, capability.maxMoves());
                if (planned.isPresent()) {
                    deliveries.add(new CalcDeliveryPathResponse.DeliveryDto(null, returnPath));
                    totalMoves += returnPath.size();
                    trips++;
                    currentMoves = 0;
                    currentCapacity = 0.0;
                }
            }
            if (planned.isEmpty()) {
                continue;
            }

            PlannedDelivery leg = planned.get();
            deliveries.add(new CalcDeliveryPathResponse.DeliveryDto(dispatch.id(), leg.outbound()));
            currentLocation = leg.outbound().getLast();
            returnPath = leg.returning();
            currentMoves += leg.outbound().size();
            currentCapacity += capacity;
            totalMoves += leg.outbound().size();
        }
        if (!returnPath.isEmpty()) {
            deliveries.add(new CalcDeliveryPathResponse.DeliveryDto(null, returnPath));
            totalMoves += returnPath.size();
            trips++;
        }

        double fixedCost = capability.costInitial() + capability.costFinal();
        double totalCost = fixedCost * trips + capability.costPerMove() * totalMoves;
        return new DeliveryCalculationResult(deliveries, totalMoves, totalCost);
    }

    private Optional<PlannedDelivery> planDelivery(LngLat from, LngLat destination, LngLat base,
                                                   List<ArrayList<LngLat>> restrictedRegions, int movesAvailable) {
        // Reserve the outbound start and hover and the return start in the existing move accounting.
        if (movesAvailable < 3) {
            return Optional.empty();
        }
        List<LngLat> outbound = geometryService.computePath(from, destination, restrictedRegions, movesAvailable - 3);
        if (outbound.isEmpty()) {
            return Optional.empty();
        }

        List<LngLat> returning = geometryService.computePath(outbound.getLast(), base, restrictedRegions,
                movesAvailable - outbound.size() - 1);
        if (returning.isEmpty()) {
            return Optional.empty();
        }
        // A return leg ends without a hover.
        returning.removeLast();
        return Optional.of(new PlannedDelivery(outbound, returning));
    }

    private record PlannedDelivery(List<LngLat> outbound, List<LngLat> returning) {}

    private record DeliveryCalculationResult(
            List<CalcDeliveryPathResponse.DeliveryDto> deliveries,
            int totalMoves,
            double totalCost
    ) {}

    private Map<LocalDate, List<MedDispatchRec>> groupByDate(List<MedDispatchRec> medDispatchRecs) {
        // Extract medDispatchRecs with null date
        List<MedDispatchRec> nullDateRecs = medDispatchRecs.stream()
                .filter(r -> r.date() == null)
                .toList();

        // Group records with non-null date
        Map<LocalDate, List<MedDispatchRec>> byDate =
                medDispatchRecs.stream()
                        .filter(r -> r.date() != null)
                        .collect(Collectors.groupingBy(MedDispatchRec::date));

        // Sort each date group by time
        byDate.values().forEach(list ->
                list.sort(Comparator.comparing(MedDispatchRec::time,
                        Comparator.nullsLast(Comparator.naturalOrder())))
        );

        // Add null-date group into the map
        if (!nullDateRecs.isEmpty()) {
            byDate.put(null, new ArrayList<>(nullDateRecs));
        }

        return byDate;
    }

    public List<List<Double>> buildGeoJsonCoordinates(CalcDeliveryPathResponse response) {

        if (response.dronePaths().isEmpty()) {
            return List.of();
        }

        // Use the first drone path.
        CalcDeliveryPathResponse.DronePathDto dronePath = response.dronePaths().getFirst();

        List<List<Double>> result = new ArrayList<>();

        for (CalcDeliveryPathResponse.DeliveryDto delivery : dronePath.deliveries()) {
            for (LngLat point : delivery.flightPath()) {
                result.add(List.of(point.lng(), point.lat()));
            }
        }

        return result;
    }
}
