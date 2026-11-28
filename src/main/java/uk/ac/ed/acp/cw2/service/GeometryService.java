package uk.ac.ed.acp.cw2.service;

import org.springframework.stereotype.Service;
import uk.ac.ed.acp.cw2.data.LngLat;

import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

@Service
public class GeometryService {
    private static final double EPSILON = 1e-12;
    public static final double MOVE_LENGTH = 0.00015;
    private static final int HEADING_COUNT = 16;
    private static final double HEADING_INCREMENT = 360.0 / HEADING_COUNT;
    // Coalesce nearby search states to limit memory. Check each candidate at its actual coordinates.
    private static final double SEARCH_CELL_SIZE = MOVE_LENGTH / 16;
    // Prioritize progress around obstructions while using the unweighted bound for the move budget.
    private static final double DETOUR_DISTANCE_WEIGHT = 1.5;
    private static final int MAX_SEARCH_EXPANSIONS = 40_000;
    /**
     * Calculates the Euclidean distance between two {@link LngLat} instances.     *
     *
     * @param p1 the first position
     * @param p2 the second position
     * @return the Euclidean distance between {@code p1} and {@code p2}
     */
    public double euclidean(LngLat p1, LngLat p2) {
        double dLat = p2.lat() - p1.lat();
        double dLng = p2.lng() - p1.lng();
        return Math.sqrt(dLat * dLat + dLng * dLng);
    }

    /**
     * Determines whether two {@link LngLat} objects are "close" to each other,
     *
     * @param p1 the first position
     * @param p2 the second position
     * @return {@code true} if the distance between the positions is less than
     *
     */
    public boolean isClose(LngLat p1, LngLat p2) {
        double distance = euclidean(p1, p2);

        // Add a small epsilon to account for double precision rounding near 0.00015
        // Ensures borderline equal distances (≈ 0.00015) are treated as not close
        return distance + EPSILON < MOVE_LENGTH;
    }

    /**
     * Computes the next position moving from a given starting position and angle direction.
     *
     * @param start starting LngLat {@link LngLat}
     * @param angle movement direction in degrees (0° = east, 90° = north, etc.)
     * @return a new {@link LngLat} representing the resulting coordinates
     *
     * <p><b>Assumptions:</b> The angle and position has been validated.</p>
     */
    public LngLat nextPosition(LngLat start, double angle) {
        double theta = Math.toRadians(angle);
        double newLng = angle == 90 || angle == 270 ? start.lng() : start.lng() + MOVE_LENGTH * Math.cos(theta);
        double newLat = angle == 180 ? start.lat() : start.lat() + MOVE_LENGTH * Math.sin(theta);
        return new LngLat(newLng, newLat);
    }


    /**
     * Validates whether the provided angle is within the allowed range.
     *
     * @param angle the angle in degrees
     * @return {@code true} if the angle is valid (0 ≤ angle < 360 and a multiple of 22.5°),
     *         {@code false} otherwise
     *
     */
    public boolean isValidAngle(double angle) {
        if ((angle < 0) || (angle >= 360)){
            return false;
        }
        return angle % HEADING_INCREMENT == 0;
    }
    /**
     * Returns {@code true} if the polygon has at least three vertices (assume first = last).
     * <p>
     * If your polygons are provided in <i>closed</i> form (first vertex repeated as the last),
     * this method still accepts them because 4 points (with closure) imply 3 distinct vertices.
     *
     * @param vertices vertex list (closed or open). Must not be {@code null}.
     * @return {@code true} if there are at least three vertices; {@code false} otherwise
     */
    public boolean hasAtLeastThreeVertices(List<LngLat> vertices) {
        if (vertices == null) return false;
        return vertices.size() > 3;
    }

    /**
     * Returns {@code true} if the polygon is closed (the first and last vertices are the same)
     *
     * @param vertices vertex list. Must contain at least two points to be "closed".
     * @return {@code true} if first and last vertex are the same point; else {@code false}
     */
    public boolean isClosed(List<LngLat> vertices) {
        LngLat first = vertices.getFirst();
        LngLat last = vertices.getLast();
        return first.lng().equals(last.lng()) && first.lat().equals(last.lat());
    }

    /**
     * Returns {@code true} if the line segments {@code (a,b)} and {@code (c,d)} intersect.
     * If ab or cd are same position, that represents a point
     *
     * @param a first endpoint of line AB
     * @param b second endpoint of line AB
     * @param c first endpoint of line CD
     * @param d second endpoint of line CD
     *
     * @return {@code true} if lines ab and cd intersect; {@code false} otherwise
     */
    public boolean isIntersects(LngLat a, LngLat b, LngLat c, LngLat d) {
        return Line2D.linesIntersect(a.lng(), a.lat(), b.lng(), b.lat(),
                c.lng(), c.lat(), d.lng(), d.lat());
    }

    /**
     * Returns {@code true} if {@code testPoint} lies on any border edge of {@code polygon}.
     *
     * @param polygon vertices
     * @return {@code true} if {@code testPoint} lies on an edge; else {@code false}
     */
    public boolean isOnBorder(LngLat testPoint, List<LngLat> polygon) {
        // iterate through all edges, verify if the point is on any edge
        for (int i = 0; i < polygon.size()-1; i++) {
            if (isIntersects(testPoint, testPoint, polygon.get(i), polygon.get(i+1))) {
                return true;
            }
        }
        return false;
    }

    /**
     * Even/odd ray-casting, determine point in or on-edge-of polygon
     * <p>
     * Algorithm:
     * <ol>
     *   <li>If {@code testPoint} lies on the border, return {@code true}.</li>
     *   <li>Cast a ray from {@code castPoint} to {@code testPoint} and count intersections
     *       with polygon edges, correcting for vertex hits to avoid double counting.</li>
     *   <li>Odd number of intersections ⇒ inside; even ⇒ outside.</li>
     * </ol>
     *
     * @param castPoint arbitrary point used as the ray origin (should not be colinear with many edges)
     * @param testPoint the point to classify
     * @param polygon   polygon vertices (closed or open). Must have at least 3 vertices.
     * @return {@code true} if inside or on border; {@code false} otherwise
     */
    public boolean isInRegion(LngLat castPoint, LngLat testPoint, List<LngLat> polygon) {
        // Border check first (fast exit)
        if (isOnBorder(testPoint, polygon)) {
            return true;
        }

        int intersections = 0;
        int vertexHits = 0;

        // iterate through all edges
        for (int i = 0; i < polygon.size()-1; i++) {
            LngLat vertex1 = polygon.get(i);
            LngLat vertex2 = polygon.get(i + 1);

            boolean hitVertex1 = isIntersects(castPoint, testPoint, vertex1, vertex1);
            boolean hitVertex2 = isIntersects(castPoint, testPoint, vertex2, vertex2);

            if (hitVertex1 && hitVertex2) {         // ray cast overlaps edge
                vertexHits += 2 ;

            } else if (isIntersects(castPoint, testPoint, vertex1, vertex2)) {

                // intersection is exactly at a vertex
                // count as vertexHits to avoid double intersection count
                if (hitVertex1 || hitVertex2) {
                    vertexHits += 1;
                } else {
                    intersections += 1;
                }
            }

        }
        intersections += vertexHits / 2 ;   // two vertex hits -> one edge crossing

        // odd->inside, even->outside
        return intersections % 2 != 0;
    }

    /**
     * Plans a flight using fixed-length moves and returns an empty list if no safe route is found.
     * A successful path includes the starting position and repeats the arrival position for the hover.
     * The move budget counts movement steps.
     */
    public List<LngLat> computePath(LngLat start, LngLat end, List<ArrayList<LngLat>> restrictedRegions,
                                    double maxMoves) {
        if (start == null || end == null || !start.isValid() || !end.isValid()
                || !Double.isFinite(maxMoves) || maxMoves < 0) {
            return List.of();
        }
        int moveLimit = (int) maxMoves;
        if (remainingMoves(start, end) > moveLimit) {
            return List.of();
        }

        List<RestrictedPolygon> obstacles = restrictedRegions == null ? List.of()
                : restrictedRegions.stream().map(RestrictedPolygon::new).toList();
        if (!isMovementClear(start, start, obstacles)) {
            return List.of();
        }

        // Keep the direct route when each step is safe. Search from the start if a detour is needed.
        List<LngLat> path = new ArrayList<>();
        path.add(start);
        LngLat current = start;
        for (int moves = 0; moves < moveLimit && !isClose(current, end); moves++) {
            LngLat next = nextPosition(current, movingDirection(current, end));
            if (!isMovementClear(current, next, obstacles)) {
                return searchRoute(start, end, obstacles, moveLimit);
            }
            path.add(next);
            current = next;
        }
        if (!isClose(current, end)) {
            return searchRoute(start, end, obstacles, moveLimit);
        }
        path.add(current);
        return path;
    }

    private List<LngLat> searchRoute(LngLat start, LngLat end, List<RestrictedPolygon> obstacles, int moveLimit) {
        PriorityQueue<RouteNode> frontier = new PriorityQueue<>(Comparator.comparingDouble(RouteNode::score)
                .thenComparingDouble(RouteNode::remainingMoves));
        Map<RouteCell, Integer> bestMoves = new HashMap<>();
        frontier.add(new RouteNode(start, null, 0, remainingMoves(start, end)));
        bestMoves.put(RouteCell.at(start), 0);

        int expanded = 0;
        while (!frontier.isEmpty() && expanded < MAX_SEARCH_EXPANSIONS) {
            RouteNode current = frontier.remove();
            if (current.moves() != bestMoves.get(RouteCell.at(current.position()))) {
                continue;
            }
            if (current.moves() == moveLimit) {
                continue;
            }
            expanded++;
            int nextMoves = current.moves() + 1;
            for (int heading = 0; heading < HEADING_COUNT; heading++) {
                LngLat next = nextPosition(current.position(), heading * HEADING_INCREMENT);
                double remaining = remainingMoves(next, end);
                if (nextMoves + remaining > moveLimit) {
                    continue;
                }
                boolean arrived = isClose(next, end);
                RouteCell cell = RouteCell.at(next);
                if (!arrived && (nextMoves == moveLimit
                        || nextMoves >= bestMoves.getOrDefault(cell, Integer.MAX_VALUE))) {
                    continue;
                }
                if (!isMovementClear(current.position(), next, obstacles)) {
                    continue;
                }
                RouteNode candidate = new RouteNode(next, current, nextMoves, remaining);
                if (arrived) {
                    return buildPath(candidate);
                }
                bestMoves.put(cell, nextMoves);
                frontier.add(candidate);
            }
        }
        return List.of();
    }

    private double remainingMoves(LngLat position, LngLat end) {
        // Straight-line lower bound accounting for the permitted stopping distance.
        return Math.max(0, (euclidean(position, end) - EPSILON) / MOVE_LENGTH - 1);
    }

    private List<LngLat> buildPath(RouteNode arrival) {
        List<LngLat> path = new ArrayList<>();
        for (RouteNode node = arrival; node != null; node = node.previous()) {
            path.add(node.position());
        }
        Collections.reverse(path);
        path.add(arrival.position());
        return path;
    }

    private boolean isMovementClear(LngLat from, LngLat to, List<RestrictedPolygon> obstacles) {
        return to.isValid() && obstacles.stream().noneMatch(obstacle -> obstacle.blocks(from, to));
    }

    private record RouteNode(LngLat position, RouteNode previous, int moves, double remainingMoves) {
        double score() {
            return moves + DETOUR_DISTANCE_WEIGHT * remainingMoves;
        }
    }

    private record RouteCell(long lng, long lat) {
        static RouteCell at(LngLat position) {
            return new RouteCell(Math.round(position.lng() / SEARCH_CELL_SIZE),
                    Math.round(position.lat() / SEARCH_CELL_SIZE));
        }
    }

    final class RestrictedPolygon {
        private final List<LngLat> vertices;
        private final Path2D.Double interior;
        private final double minLng;
        private final double maxLng;
        private final double minLat;
        private final double maxLat;

        RestrictedPolygon(List<LngLat> vertices) {
            this.vertices = List.copyOf(vertices);
            interior = new Path2D.Double(Path2D.WIND_EVEN_ODD);
            LngLat first = this.vertices.getFirst();
            interior.moveTo(first.lng(), first.lat());
            for (int i = 1; i < this.vertices.size(); i++) {
                LngLat vertex = this.vertices.get(i);
                interior.lineTo(vertex.lng(), vertex.lat());
            }
            interior.closePath();
            // Read extrema from the vertices so min + width rounding cannot shrink the bounds.
            minLng = this.vertices.stream().mapToDouble(LngLat::lng).min().orElseThrow();
            maxLng = this.vertices.stream().mapToDouble(LngLat::lng).max().orElseThrow();
            minLat = this.vertices.stream().mapToDouble(LngLat::lat).min().orElseThrow();
            maxLat = this.vertices.stream().mapToDouble(LngLat::lat).max().orElseThrow();
        }

        boolean blocks(LngLat from, LngLat to) {
            // Strict comparisons keep segments that just touch the bounding box.
            if (Math.max(from.lng(), to.lng()) < minLng
                    || Math.min(from.lng(), to.lng()) > maxLng
                    || Math.max(from.lat(), to.lat()) < minLat
                    || Math.min(from.lat(), to.lat()) > maxLat) {
                return false;
            }
            if (interior.contains(from.lng(), from.lat()) || interior.contains(to.lng(), to.lat())) {
                return true;
            }

            LngLat edgeStart = vertices.getLast();
            for (LngLat edgeEnd : vertices) {
                if (edgeStart.lng().doubleValue() == edgeEnd.lng()
                        && edgeStart.lat().doubleValue() == edgeEnd.lat()) {
                    continue;
                }
                if (isIntersects(from, to, edgeStart, edgeEnd)) {
                    return true;
                }
                edgeStart = edgeEnd;
            }
            return false;
        }
    }

    // find the closest valid moving angle based on two given lnglat
    public double movingDirection(LngLat from, LngLat to) {
        // Calculate the angle using atan2 (-180 to 180)
        double angleRadians = Math.atan2(to.lat() - from.lat(), to.lng() - from.lng());
        double angleDegrees = Math.toDegrees(angleRadians);

        // Normalize to 0-360 range
        if (angleDegrees < 0) {
            angleDegrees += 360;
        }

        double validAngle = Math.round(angleDegrees / HEADING_INCREMENT) * HEADING_INCREMENT;
        // Potential edge case
        if (validAngle == 360) {
            validAngle = 0;
        }
        return validAngle;
    }
}
