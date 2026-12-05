package uk.ac.ed.acp.cw2.service;

import org.springframework.stereotype.Service;
import uk.ac.ed.acp.cw2.data.LngLat;
import uk.ac.ed.acp.cw2.dto.*;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;
import java.util.stream.Collectors;

import static java.lang.Double.parseDouble;
import static java.lang.Boolean.parseBoolean;
import static java.lang.Integer.parseInt;

@Service
public class DroneService {
    private final IlpDataService ilpDataService;
    private final GeometryService geometryService;
    public DroneService(IlpDataService ilpDataService, GeometryService geometryService) {
        this.ilpDataService = ilpDataService;
        this.geometryService = geometryService;
    }
    public List<String> findDronesWithCooling(boolean state) {
        return ilpDataService.getDrones().stream()
                .filter(d -> d.capability().cooling() == state)
                .map(DroneDto::id)
                .map(String::valueOf)
                .toList();
    }
    public Optional<DroneDto> findDroneDetailsById(String id) {
        return ilpDataService.getDrones().stream()
                .filter(d -> d.id().equals(id))
                .findFirst();
    }

    public List<String> queryDronesAsPath(String attribute, String value) {
        Query query = new Query(attribute.trim().toLowerCase(), "=", value);

        return ilpDataService.getDrones().stream()
                .filter(d -> matches(d, query))
                .map(DroneDto::id)
                .toList();
    }

    public List<String> queryDrones(List<QueryRequest> queryRequests) {
        final var normalized = queryRequests.stream()
                .map(q -> new Query(q.attribute().trim().toLowerCase(),
                        q.operator().trim(),
                        q.value().trim()))
                .toList();

        return ilpDataService.getDrones().stream()
                .filter(d -> matchesAll(d, normalized))
                .map(DroneDto::id)
                .toList();
    }
    private record Query(String attr, String op, String val) {}

    private boolean matchesAll(DroneDto d, List<Query> queries) {
        for (var q : queries) {
            if (!matches(d, q)) return false;
        }
        return true;
    }

    private boolean matches(DroneDto d, Query q) {
        return switch (q.attr) {
            case "id" -> String.valueOf(d.id()).equals(q.val());
            case "name" -> String.valueOf(d.name()).equals(q.val());

            // capability
            case "capacity" -> compareNumeric(d.capability().capacity(), q);
            case "maxmoves" -> compareNumeric((double)d.capability().maxMoves(), q);
            case "costpermove" -> compareNumeric(d.capability().costPerMove(), q);
            case "costinitial" -> compareNumeric(d.capability().costInitial(), q);
            case "costfinal" -> compareNumeric(d.capability().costFinal(), q);
            case "cooling" -> d.capability().cooling() == parseBoolean(q.val());
            case "heating" -> d.capability().heating() == parseBoolean(q.val());

            default -> false; // unknown attribute
        };
    }

    private static boolean compareNumeric(double actual, Query q) {
        Double attrValue = parseDouble(q.val);
        if (attrValue == null) return false;
        return switch (q.op) {
            case "="  -> Double.compare(actual, attrValue) == 0;
            case "!=" -> Double.compare(actual, attrValue) != 0;
            case "<"  -> actual <  attrValue;
            case ">"  -> actual >  attrValue;
            default   -> false;
        };
    }

    // check drones that satisfy all medDispatchRecs in ONE go
    public List<String> queryAvailableDrones(List<MedDispatchRec> medDispatchRecs) {
        if (!hasValidDispatchCapacities(medDispatchRecs)) {
            return List.of();
        }

        List<DroneDto> drones = ilpDataService.getDrones();
        List<DroneForServicePointDto> dronesForServicePoints = ilpDataService.getDronesForServicePoints();

        // Build map of each droneId -> all its availability slots
        Map<String, List<DroneForServicePointDto.DroneAvailability.AvailabilitySlot>> availability = new HashMap<>();
        for (DroneForServicePointDto servicePoint : dronesForServicePoints) {
            for (DroneForServicePointDto.DroneAvailability droneAvailability : servicePoint.drones()) {
                String droneId = droneAvailability.id();
                availability.computeIfAbsent(droneId, k -> new ArrayList<>())
                        .addAll(droneAvailability.availability());
            }
        }

        double totalCapacity = medDispatchRecs.stream()
                .map(MedDispatchRec::requirements)
                .mapToDouble(MedDispatchRec.Requirements::capacity)
                .sum();

        return drones.stream()
                .filter(drone -> canHandleAll(drone, medDispatchRecs, availability.get(drone.id())))
                .filter(drone -> canCarryAllInOneGo(drone, totalCapacity))
                .map(DroneDto::id)
                .toList();
    }
    private boolean canCarryAllInOneGo(DroneDto drone, double totalCapacity) {
        return drone.capability().capacity() >= totalCapacity;
    }
    // check drones that satisfy all medDispatchRecs in multiple goes
    public List<String> queryAvailableDronesNoCapacity(List<MedDispatchRec> medDispatchRecs) {
        if (!hasValidDispatchCapacities(medDispatchRecs)) {
            return List.of();
        }

        List<DroneDto> drones = ilpDataService.getDrones();
        List<DroneForServicePointDto> dronesForServicePoints = ilpDataService.getDronesForServicePoints();

        // Build map of each droneId -> all its availability slots
        Map<String, List<DroneForServicePointDto.DroneAvailability.AvailabilitySlot>> availability = new HashMap<>();
        for (DroneForServicePointDto servicePoint : dronesForServicePoints) {
            for (DroneForServicePointDto.DroneAvailability droneAvailability : servicePoint.drones()) {
                String droneId = droneAvailability.id();
                availability.computeIfAbsent(droneId, k -> new ArrayList<>())
                        .addAll(droneAvailability.availability());
            }
        }

        return drones.stream()
                .filter(drone -> canHandleAll(drone, medDispatchRecs, availability.get(drone.id())))
                .map(DroneDto::id)
                .toList();
    }

    private boolean hasValidDispatchCapacities(List<MedDispatchRec> dispatches) {
        if (dispatches == null || dispatches.isEmpty()) {
            return false;
        }
        for (MedDispatchRec dispatch : dispatches) {
            if (dispatch == null || dispatch.requirements() == null) {
                return false;
            }
            Double capacity = dispatch.requirements().capacity();
            if (capacity == null || !Double.isFinite(capacity) || capacity < 0) {
                return false;
            }
        }
        return true;
    }

    public List<String> sortByServicePointDistance(List<String> droneIDs, LngLat destination) {
        if (droneIDs == null || droneIDs.isEmpty() || destination == null) {
            return List.of();
        }

        return droneIDs.stream()
                .sorted(Comparator.comparingDouble(droneId -> {
                    LngLat spLoc = findServicePointLocationForDrone(droneId);
                    if (spLoc == null) {
                        // If no service point, treat as "very far away"
                        return Double.POSITIVE_INFINITY;
                    }
                    return geometryService.euclidean(spLoc, destination);
                }))
                .collect(Collectors.toList());
    }


    /** Check one drone -> all MedDispatcheRec */
    private boolean canHandleAll(DroneDto drone, List<MedDispatchRec> medDispatchRecs,
                                 List<DroneForServicePointDto.DroneAvailability.AvailabilitySlot> slots) {
        if (slots == null || slots.isEmpty()) {
            return false;
        }

        for (MedDispatchRec rec : medDispatchRecs) {
            if (!matchesRequirements(drone, rec, slots)) {
                return false;
            }
        }
        return true;
    }

    /** Check one drone -> one MedDispatchRec (capabilities + availability). */
    private boolean matchesRequirements(DroneDto drone, MedDispatchRec rec,
                                        List<DroneForServicePointDto.DroneAvailability.AvailabilitySlot> slots) {

        DroneDto.Capability cap = drone.capability();
        MedDispatchRec.Requirements req = rec.requirements();

        // capacity, cooling, heating
        if (req.capacity() >= cap.capacity() || req.cooling() && !cap.cooling() || req.heating() && !cap.heating()) {
            return false;
        }

        // approx maxCost
        if (req.maxCost() != null) {
            LngLat from = findServicePointLocationForDrone(drone.id());
            LngLat to = new LngLat(rec.delivery().lng(), rec.delivery().lat());
            List<ArrayList<LngLat>> restrictedRegions = ilpDataService.getRestrictedAreas()
                    .stream().map(RestrictedAreaDto::vertices).toList();

            List<LngLat> path = geometryService.computePath(from, to, restrictedRegions, cap.maxMoves());
            if (path.isEmpty()) {
                return false;
            }
            int approxMoves = path.size();
            double approxCost =  approxMoves * drone.capability().costPerMove() + drone.capability().costInitial() + drone.capability().costFinal();

            if (approxCost > req.maxCost()) {
                return false;
            }
        }

        // date & time availability
        // If date or time missing, we treat as "no time restriction"
        if (rec.date() == null || rec.time() == null) {
            return true;
        }
        return isAvailableAt(slots, rec.date(), rec.time());
    }

    private boolean isAvailableAt(List<DroneForServicePointDto.DroneAvailability.AvailabilitySlot> slots,
                                  LocalDate date, LocalTime time) {

        // check dayOfWeek & time range
        DayOfWeek dayOfWeek = date.getDayOfWeek();
        return slots.stream().anyMatch(slot -> slot.dayOfWeek() == dayOfWeek &&
                !time.isBefore(slot.from()) && !time.isAfter(slot.until())
        );
    }

    public LngLat findServicePointLocationForDrone(String droneId) {
        List<DroneForServicePointDto> mapping = ilpDataService.getDronesForServicePoints();
        List<ServicePointDto> servicePoints = ilpDataService.getServicePoints();

        // look up drone in each service points
        Integer spId = null;
        for (DroneForServicePointDto sp : mapping) {
            for (DroneForServicePointDto.DroneAvailability da : sp.drones()) {
                if (da.id().equals(droneId)) {
                    spId = sp.servicePointId();
                    break;
                }
            }
            if (spId != null) break;
        }
        if (spId == null) return null;

        // return the LngLat of service point
        for (ServicePointDto sp : servicePoints) {
            if (sp.id() == spId) {
                var loc = sp.location();
                return new LngLat(loc.lng(), loc.lat());
            }
        }
        return null;
    }

}
