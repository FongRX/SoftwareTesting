package uk.ac.ed.acp.cw2.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.*;
import uk.ac.ed.acp.cw2.data.*;
import uk.ac.ed.acp.cw2.dto.*;
import uk.ac.ed.acp.cw2.service.*;

import java.net.URL;
import java.util.List;
import java.util.Map;

/**
 * Controller class that handles various HTTP endpoints for the application.
 * Provides functionality for serving the index page, retrieving a static UUID,
 * and managing key-value pairs through POST requests.
 */
@RestController()
@RequestMapping("/api/v1")
public class ServiceController {

    private static final Logger logger = LoggerFactory.getLogger(ServiceController.class);
    private final GeometryService geometryService;
    private final DroneService droneService;
    private final DeliveryService deliveryService;

    public ServiceController(GeometryService geometryService, DroneService droneService, DeliveryService deliveryService) {
        this.geometryService = geometryService;
        this.droneService = droneService;
        this.deliveryService = deliveryService;
    }
    @Value("${ilp.service.url}")
    public URL serviceUrl;


    @GetMapping("/")
    public String index() {
        return "<html><body>" +
                "<h1>Welcome from ILP</h1>" +
                "<h4>ILP-REST-Service-URL:</h4> <a href=\"" + serviceUrl + "\" target=\"_blank\"> " + serviceUrl+ " </a>" +
                "</body></html>";
    }

    @GetMapping("/uid")
    public String uid() {
        logger.info("GET /api/v1/uid");
        return "s2568597";
    }

    @PostMapping("/distanceTo")
    public ResponseEntity<Double> distanceTo(@RequestBody TwoPositionsRequest request) {
        logger.info("POST /api/v1/distanceTo");
        if (request == null || request.position1() == null || request.position2() == null) {
            logger.warn("Bad request: missing position data");
            return ResponseEntity.badRequest().build();
        }

        // Validate positions
        if (!request.position1().isValid() || !request.position2().isValid()) {
            logger.warn("Bad request: Invalid longitude/latitude values in request: {}", request);
            return ResponseEntity.badRequest().build();
        }

        Double distance = geometryService.euclidean(request.position1(), request.position2());
        return ResponseEntity.ok(distance);
    }

    @PostMapping("/isCloseTo")
    public ResponseEntity<Boolean> isCloseTo(@RequestBody TwoPositionsRequest request) {
        logger.info("POST /api/v1/isCloseTo");
        if (request == null || request.position1() == null || request.position2() == null) {
            logger.warn("Bad request: missing position data");
            return ResponseEntity.badRequest().build();
        }

        // Validate positions
        if (!request.position1().isValid() || !request.position2().isValid()) {
            logger.warn("Bad request: Invalid longitude/latitude values in request: {}", request);
            return ResponseEntity.badRequest().build();
        }

        Boolean isCloseTo= geometryService.isClose(request.position1(), request.position2());
        return ResponseEntity.ok(isCloseTo);
    }

    @PostMapping("/nextPosition")
    public ResponseEntity<LngLat> nextPosition(@RequestBody NextPositionRequest request) {
        logger.info("POST /api/v1/nextPosition");
        if (request == null || request.start() == null || request.angle() == null) {
            logger.warn("Bad request: missing data");
            return ResponseEntity.badRequest().build();
        }

        // Validate start position
        if (!request.start().isValid()) {
            logger.warn("Bad request: Invalid start position in request: {}", request.start());
            return ResponseEntity.badRequest().build();
        }

        // Validate angle
        if (!geometryService.isValidAngle(request.angle())) {
            logger.warn("Bad request: nextPosition: invalid angle: {}", request.angle());
            return ResponseEntity.badRequest().build();
        }

        LngLat nextPosition = geometryService.nextPosition(request.start(), request.angle());
        return ResponseEntity.ok(nextPosition);
    }

    @PostMapping("/isInRegion")
    public ResponseEntity<Boolean> isInRegion(@RequestBody IsInRegionRequest request) {
        logger.info("POST /api/v1/isInRegion");
        if (request == null || request.position() == null || request.region() == null ||
                request.region().vertices() == null || request.region().name() == null ||
                request.region().vertices().size() < 4) {
            logger.warn("Bad request: missing data or invalid polygon as region).");
            return ResponseEntity.badRequest().build();
        }

        LngLat testPoint = request.position();
        Region region = request.region();

        // Validate test point and region vertices
        if (!testPoint.isValid()) {
            logger.warn("Bad request: Invalid test position in request: {}", testPoint);
            return ResponseEntity.badRequest().build();
        }
        for (LngLat v : region.vertices()) {
            if (!v.isValid()) {
                logger.warn("Bad request: Invalid vertex in request: {}", v);
                return ResponseEntity.badRequest().build();
            }
        }

        // Validate closed region
        if (!geometryService.isClosed(region.vertices()) || !geometryService.hasAtLeastThreeVertices(region.vertices())) {
            logger.warn("Bad request: Region not closed or insufficient unique vertices.");
            return ResponseEntity.badRequest().build();
        }

        // Ray casting
        LngLat castPoint = region.getOutsidePoint();
        boolean inside = geometryService.isInRegion(castPoint, testPoint, region.vertices());
        return ResponseEntity.ok(inside);
    }

    // ========== 2) STATIC QUERIES ==========
    @GetMapping("/dronesWithCooling/{state}")
    public ResponseEntity<List<String>> dronesWithCooling(@PathVariable boolean state) {
        logger.info("GET /api/v1/dronesWithCooling/" + state);
        return ResponseEntity.ok(droneService.findDronesWithCooling(state));
    }

    @GetMapping("/droneDetails/{id}")
    public ResponseEntity<?> droneDetails(@PathVariable String id) {
        logger.info("GET /api/v1/droneDetails/" + id);
        return droneService.findDroneDetailsById(id)
                .<ResponseEntity<?>>map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    // ========== 3) DYNAMIC QUERIES ==========
    @GetMapping("/queryAsPath/{attribute}/{value}")
    public ResponseEntity<List<String>> queryAsPath(@PathVariable String attribute, @PathVariable String value) {
        logger.info("GET /api/v1/queryAsPath/" + attribute + "/" + value);
        return ResponseEntity.ok(droneService.queryDronesAsPath(attribute, value));
    }

    @PostMapping("/query")
    public ResponseEntity<List<String>> query(@RequestBody List<QueryRequest> request) {
        logger.info("POST /api/v1/query");
        return ResponseEntity.ok(droneService.queryDrones(request));
    }

    // ========== 4) Drone availability queries ===========
    @PostMapping("/queryAvailableDrones")
    public ResponseEntity<List<String>> queryAvailableDrones(@RequestBody List<MedDispatchRec> request) {
        logger.info("POST /api/v1/queryAvailableDrones");
        return ResponseEntity.ok(droneService.queryAvailableDrones(request));
    }

    @ExceptionHandler(DeliveryService.DuplicateDispatchIdException.class)
    public ResponseEntity<Map<String, String>> duplicateDispatchId(DeliveryService.DuplicateDispatchIdException error) {
        return ResponseEntity.badRequest().body(Map.of("message", error.getMessage()));
    }

    @PostMapping("/calcDeliveryPath")
    public ResponseEntity<CalcDeliveryPathResponse> calcDeliveryPath(@RequestBody List<MedDispatchRec> request) {
        logger.info("POST /api/v1/calcDeliveryPath");
        CalcDeliveryPathResponse plan = deliveryService.calcDeliveryPath(request);
        return ResponseEntity.ok(plan);
    }

    @PostMapping("/calcDeliveryPathAsGeoJson")
    public ResponseEntity<Map<String, Object>> calcDeliveryPathAsGeoJson(
            @RequestBody List<MedDispatchRec> dispatches) {
        logger.info("POST /api/v1/calcDeliveryPathAsGeoJson");
        CalcDeliveryPathResponse deliveryPath = deliveryService.calcDeliveryPath(dispatches);

        // List<List<Double>> like [[lng, lat], [lng, lat], ...]
        List<List<Double>> coords = deliveryService.buildGeoJsonCoordinates(deliveryPath);
        if (coords.isEmpty()) {
            return ResponseEntity.ok(Map.of("type", "FeatureCollection", "features", List.of()));
        }

        Map<String, Object> geometry = Map.of(
                "type", "LineString",
                "coordinates", coords
        );

        Map<String, Object> feature = Map.of(
                "type", "Feature",
                "properties", Map.of(),   // or some metadata if you want
                "geometry", geometry
        );

        Map<String, Object> featureCollection = Map.of(
                "type", "FeatureCollection",
                "features", List.of(feature)
        );

        // Spring will turn this Map into proper JSON
        return ResponseEntity.ok(featureCollection);
    }

}
