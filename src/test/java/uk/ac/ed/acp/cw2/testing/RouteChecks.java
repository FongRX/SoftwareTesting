package uk.ac.ed.acp.cw2.testing;

import uk.ac.ed.acp.cw2.data.LngLat;
import uk.ac.ed.acp.cw2.dto.RestrictedAreaDto;

import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** Independent, test-only check for closed polygons, including contact with their boundary. */
public final class RouteChecks {
    private RouteChecks() {}

    public static void assertClear(String routeId, List<LngLat> path, List<RestrictedAreaDto> regions) {
        assertTrue(!path.isEmpty(), () -> routeId + " has an empty flight path");
        assertTrue(path.stream().allMatch(p -> p != null && p.isValid()),
                () -> routeId + " has invalid coordinates: " + path);
        List<String> violations = violations(routeId, path, regions);
        assertTrue(violations.isEmpty(), () -> String.join(System.lineSeparator(), violations));
    }

    public static List<String> violations(String routeId, List<LngLat> path, List<RestrictedAreaDto> regions) {
        List<String> violations = new ArrayList<>();
        for (RestrictedAreaDto region : regions) {
            List<LngLat> vertices = region.vertices();
            Path2D.Double polygon = new Path2D.Double();
            polygon.moveTo(vertices.getFirst().lng(), vertices.getFirst().lat());
            for (LngLat vertex : vertices.subList(1, vertices.size())) {
                polygon.lineTo(vertex.lng(), vertex.lat());
            }
            polygon.closePath();

            for (int index = 0; index < path.size(); index++) {
                LngLat start = path.get(Math.max(0, index - 1));
                LngLat end = path.get(index);
                String reason = polygon.contains(start.lng(), start.lat())
                        || polygon.contains(end.lng(), end.lat()) ? "waypoint inside" : null;
                if (reason == null && touchesEdge(start, end, vertices)) {
                    reason = "segment intersects boundary";
                }
                if (reason != null) {
                    violations.add("%s segment=%d %s -> %s region=%d (%s): %s"
                            .formatted(routeId, Math.max(0, index - 1), start, end, region.id(), region.name(), reason));
                }
            }
        }
        return violations;
    }

    private static boolean touchesEdge(LngLat start, LngLat end, List<LngLat> vertices) {
        Line2D.Double movement = new Line2D.Double(start.lng(), start.lat(), end.lng(), end.lat());
        for (int i = 1; i < vertices.size(); i++) {
            LngLat a = vertices.get(i - 1);
            LngLat b = vertices.get(i);
            if (movement.intersectsLine(a.lng(), a.lat(), b.lng(), b.lat())) {
                return true;
            }
        }
        return false;
    }

    public static RestrictedAreaDto region(int id, LngLat... vertices) {
        return new RestrictedAreaDto("test region " + id, id, new RestrictedAreaDto.Limits(0, 120),
                new ArrayList<>(List.of(vertices)));
    }

    public static RestrictedAreaDto rectangle(int id, double left, double bottom, double right, double top) {
        LngLat first = new LngLat(left, bottom);
        return region(id, first, new LngLat(right, bottom), new LngLat(right, top),
                new LngLat(left, top), first);
    }
}
