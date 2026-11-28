package uk.ac.ed.acp.cw2.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.MethodSource;
import uk.ac.ed.acp.cw2.data.LngLat;
import uk.ac.ed.acp.cw2.data.Region;
import uk.ac.ed.acp.cw2.dto.RestrictedAreaDto;

import java.time.Duration;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;
import static uk.ac.ed.acp.cw2.testing.RouteChecks.*;

class RestrictedAreaTest {
    private final GeometryService geometry = new GeometryService();

    @ParameterizedTest(name = "{0}")
    @CsvSource({
            "outside,     -0.01, 0.5, false",
            "inside,       0.50, 0.5, true",
            "edge,         0.00, 0.5, true",
            "vertex,       1.00, 1.0, true",
            "near outside, 1.00000001, 0.5, false",
            "near inside,  0.99999999, 0.5, true"
    })
    void PointClassification(String description, double lng, double lat, boolean expected) {
        Region square = new Region("unit square", rectangle(9, 0, 0, 1, 1).vertices());
        assertEquals(expected, geometry.isInRegion(square.getOutsidePoint(), p(lng, lat), square.vertices()), description);
    }

    @ParameterizedTest(name = "oracle: {0}")
    @MethodSource("movementCases")
    void OracleChecksManuallyClassifiedSegments(String name, RestrictedAreaDto area, boolean blocked) {
        var found = violations(name, List.of(p(0, 0), p(0.00015, 0)), List.of(area));
        assertEquals(blocked, !found.isEmpty(), () -> name + " => " + found);
        if (blocked) {
            assertTrue(found.getFirst().contains("segment=0"));
            assertTrue(found.getFirst().contains("region=" + area.id() + " "));
        }
    }

    @ParameterizedTest(name = "movement predicate: {0}")
    @MethodSource("movementCases")
    void movementIntersectsRestrictedPolygon(String name, RestrictedAreaDto area, boolean blocked) {
        var polygon = geometry.new RestrictedPolygon(area.vertices());
        assertEquals(blocked, polygon.blocks(p(0, 0), p(.00015, 0)), name);
    }

    @Test
    void noRouteWhenEveryReachableMoveIsBlockedWithinBudget() {
        var area = rectangle(12, .00004, -.0001, .00009, .0001);
        assertTrue(geometry.computePath(p(0, 0), p(.00026, 0), List.of(area.vertices()), 1).isEmpty());
    }

    @Test
    void noRouteWhenTheInitialHoverIsOnARestrictedBoundary() {
        var area = rectangle(13, 0, 0, .0002, .0002);
        assertTrue(geometry.computePath(p(0, 0), p(-.0001, 0), List.of(area.vertices()), 1).isEmpty());
    }

    @Test
    void movementOnABoundaryNearZeroLongitudeIsBlocked() {
        double boundary = 1e-18;
        var area = rectangle(14, -1, 0, boundary, .25);
        var polygon = geometry.new RestrictedPolygon(area.vertices());
        assertTrue(polygon.blocks(p(boundary, .1), p(boundary, .10015)));
    }

    static Stream<Arguments> movementCases() {
        return Stream.of(
                Arguments.of("clear movement", rectangle(1, .00004, .00004, .00009, .00010), false),
                Arguments.of("endpoint inside", rectangle(2, .00012, -.00002, .00017, .00002), true),
                Arguments.of("outside to outside interior crossing", rectangle(3, .00004, -.00003, .00009, .00003), true),
                Arguments.of("corner crossing", region(4, p(.00004, .00004), p(.00006, -.00001),
                        p(.00011, .00004), p(.00004, .00004)), true),
                Arguments.of("vertex touch", region(5, p(.00004, .00004), p(.00006, 0),
                        p(.00011, .00004), p(.00004, .00004)), true),
                Arguments.of("along an edge", rectangle(6, .00004, 0, .00009, .00004), true),
                Arguments.of("edge touch at endpoint", rectangle(7, .00015, -.00005, .00020, .00005), true),
                Arguments.of("near miss", rectangle(8, .00004, 1e-8, .00009, .00004), false)
        );
    }

    @ParameterizedTest(name = "route: {0}")
    @MethodSource("routeCases")
    void RouteAvoidsForbiddenMovements(String name, List<RestrictedAreaDto> areas) {
        LngLat start = p(0, 0);
        LngLat destination = p(.00030, 0);
        List<LngLat> route = assertTimeoutPreemptively(Duration.ofSeconds(2),
                () -> geometry.computePath(start, destination,
                        areas.stream().map(RestrictedAreaDto::vertices).toList(), 100));
        assertEquals(start, route.getFirst());
        assertClear(name, route, areas);
        assertTrue(Math.hypot(route.getLast().lng() - destination.lng(),
                route.getLast().lat() - destination.lat()) < .00015, "route did not reach its destination");
    }

    static Stream<Arguments> routeCases() {
        Stream<Arguments> simple = movementCases().map(args -> {
            Object[] values = args.get();
            return Arguments.of(values[0], List.of(values[1]));
        });
        // Two concave regions leave a narrow, straight corridor for the route.
        RestrictedAreaDto concave = region(10, p(.00003, .00002), p(.00023, .00002),
                p(.00023, .00012), p(.00012, .00012), p(.00012, .00005), p(.00003, .00005), p(.00003, .00002));
        return Stream.concat(simple, Stream.of(Arguments.of("concave region and narrow passage",
                List.of(concave, rectangle(11, .00003, -.00008, .00023, -.00002)))));
    }

    @Test
    void OracleDetectsAStandaloneWaypointOnTheBoundary() {
        assertFalse(violations("single waypoint", List.of(p(0, .5)),
                List.of(rectangle(9, 0, 0, 1, 1))).isEmpty());
    }

    private static LngLat p(double lng, double lat) {
        return new LngLat(lng, lat);
    }
}
