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
                        if (droneRecs.containsKey(droneIdForRec)) {
                            droneRecs.get(droneIdForRec).add(rec);
                        } else {
                            droneRecs.put(droneIdForRec, List.of(rec));
                        }
                    }
                }
                for (var map : droneRecs.entrySet()) {
                    String droneId = map.getKey();
                    DeliveryCalculationResult deliveries = splitDeliveries(droneId, map.getValue());
                    dronePaths.add(new CalcDeliveryPathResponse.DronePathDto(droneId, deliveries.deliveries()));
                    totalMoves += deliveries.totalMoves();
                    totalCost += deliveries.totalCost();
                }
            } else{
                String droneId = candidateDroneIds.getFirst();
                DeliveryCalculationResult deliveries = splitDeliveries(droneId, dayRecs);
                dronePaths.add(new CalcDeliveryPathResponse.DronePathDto(droneId, deliveries.deliveries()));
                totalMoves += deliveries.totalMoves();
                totalCost += deliveries.totalCost();
            }
        }
        return new CalcDeliveryPathResponse(totalCost, totalMoves, dronePaths);
    }

    // split medDispatchRecs into deliveries (same drone)
    private DeliveryCalculationResult splitDeliveries(String droneId, List<MedDispatchRec> medDispatchRecs) {
        DroneDto droneDetails = droneService.findDroneDetailsById(droneId).orElse(null);
        LngLat servicePoint = droneService.findServicePointLocationForDrone(droneId);
        List<ArrayList<LngLat>> restrictedRegions = ilpDataService.getRestrictedAreas()
                .stream().map(RestrictedAreaDto::vertices).toList();

        double fixedCost = droneDetails.capability().costInitial() + droneDetails.capability().costFinal();
        double costPerMove = droneDetails.capability().costPerMove();
        int maxMoves = droneDetails.capability().maxMoves();
        double maxCapacity = droneDetails.capability().capacity();

        List<CalcDeliveryPathResponse.DeliveryDto> deliveries = new ArrayList<>();
        int totalMoves = 0;
        double totalCost = 0;
        int trips = 0;

        // Iterate over medDispatchRecs, once hit limit, make new trip
        LngLat currentLocation = servicePoint;
        List<LngLat> nextPath;
        List<LngLat> returningPath;
        int currentMoves = 0;
        double currentCapacity = 0.0;

        for (MedDispatchRec currentDispatch : medDispatchRecs) {
            // path from current location to next stop
            LngLat nextLocation = new LngLat(currentDispatch.delivery().lng(), currentDispatch.delivery().lat());
            nextPath = geometryService.computePath(currentLocation,nextLocation, restrictedRegions, maxMoves + 10);
            returningPath = geometryService.computePath(nextLocation, servicePoint, restrictedRegions, maxMoves + 10);

            // check limits, including returning path
            int additionalMoves = nextPath.size() + returningPath.size();
            double additionalCapacity = currentDispatch.requirements().capacity();

            if (currentCapacity + additionalCapacity <= maxCapacity && currentMoves + additionalMoves <= maxMoves) {
                deliveries.add(new CalcDeliveryPathResponse.DeliveryDto(currentDispatch.id(), nextPath));
                currentMoves += nextPath.size();
                currentCapacity += additionalCapacity;
                currentLocation = nextLocation;

                totalMoves += nextPath.size();
            } else {
                // return to service point -> recharge
                returningPath = geometryService.computePath(currentLocation, servicePoint, restrictedRegions, maxMoves + 10);
                returningPath.removeLast();     // no hover at returning
                deliveries.add(new CalcDeliveryPathResponse.DeliveryDto(null, returningPath));

                totalMoves += returningPath.size();
                trips ++;

                // new trip
                nextPath = geometryService.computePath(servicePoint, nextLocation, restrictedRegions, maxMoves + 10);
                deliveries.add(new CalcDeliveryPathResponse.DeliveryDto(currentDispatch.id(), nextPath));
                currentMoves = nextPath.size();
                currentCapacity = additionalCapacity;
                currentLocation = nextLocation;
                totalMoves += nextPath.size();
            }
        }
        // return from last stop
        returningPath = geometryService.computePath(currentLocation, servicePoint, restrictedRegions, maxMoves + 10);
        returningPath.removeLast();     // no hover at returning
        deliveries.add(new CalcDeliveryPathResponse.DeliveryDto(null, returningPath));
        trips ++;
        totalMoves += returningPath.size();
        totalCost += (fixedCost * trips) + (costPerMove * totalMoves);

        return new DeliveryCalculationResult(deliveries, totalMoves, totalCost);
    }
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

        // ONE dronePath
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
