package uk.ac.ed.acp.cw2.service;

import org.springframework.stereotype.Service;
import uk.ac.ed.acp.cw2.data.LngLat;
import uk.ac.ed.acp.cw2.data.Region;
import uk.ac.ed.acp.cw2.dto.RestrictedAreaDto;

import java.awt.geom.Line2D;
import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.List;

@Service
public class GeometryService {
    private static final double EPSILON = 1e-12;
    public static final double MOVE_LENGTH = 0.00015;   // each movement distance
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
        double newLng = start.lng() + MOVE_LENGTH * Math.cos(theta);
        double newLat = start.lat() + MOVE_LENGTH * Math.sin(theta);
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
        return angle % 22.5 == 0;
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

    public List<LngLat> computePath(LngLat start, LngLat end, List<ArrayList<LngLat>> restrictedRegions, double maxMoves) {
        LngLat current = start;
        List<LngLat> flightPath = new ArrayList<>();
        double moves = 0;
        // Hover
        flightPath.add(start);


        while (!isClose(current, end) && moves < maxMoves) {
            double currentAngle = movingDirection(current, end);
            LngLat next = nextPosition(current, currentAngle);

            // if nextPosition hits restricted region, move along border (rectangle)
            if (restrictedRegions != null) {
                for (ArrayList<LngLat> vertices : restrictedRegions) {
                    Region region = new Region("name", vertices).expand();

                    if (isInRegion(region.getOutsidePoint(), next, vertices)) {
                        List<LngLat> pathAlongRegion = pathAvoidingRegion(current, end, region);
                        flightPath.addAll(pathAlongRegion);
                        flightPath.removeLast();    // avoid duplicate
                        next = pathAlongRegion.getLast();
                    }
                }
            }
            flightPath.add(next);
            current = next;
            moves ++;
        }

        // Final hover at destination
        flightPath.add(current);
        return flightPath;
    }

    // move along border, until edge nearest to the the end (destination)
    private List<LngLat> pathAvoidingRegion(LngLat start, LngLat end, Region region) {
        // take first 4 distinct vertices
        List<LngLat> corners = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            corners.add(region.vertices().get(i));
        }

        // Find corner nearest to start and end
        int sIdx = indexOfClosest(start, corners);
        int eIdx = indexOfClosest(end, corners);

        // Build & compare path for clockwise and counter-clockwise border paths
        List<Integer> cw = indicesClockwise(sIdx, eIdx, 4);
        List<Integer> ccw = indicesCounterClockwise(sIdx, eIdx, 4);
        double cwLen = borderLength(cw, corners);
        double ccwLen = borderLength(ccw, corners);

        List<Integer> chosen = cwLen <= ccwLen ? cw : ccw;

        // Build final path in List<LngLat>
        List<LngLat> path = new ArrayList<>();
        path.add(start);
        LngLat current = start;

        for (int idx : chosen) {
            LngLat nextCorner = corners.get(idx);
            if (!isClose(path.get(path.size() - 1), nextCorner)) {
                while (!isClose(current, nextCorner)) {
                    double movingDirection = movingDirection(current, nextCorner);
                    LngLat next = nextPosition(current, movingDirection);
                    path.add(next);
                    current = next;
                }
            }
        }
        path.removeFirst();
        return path;
    }

    private int indexOfClosest(LngLat p, List<LngLat> corners) {
        int bestIdx = 0;
        double bestDist = euclidean(p, corners.get(0));
        for (int i = 1; i < corners.size(); i++) {
            double d = euclidean(p, corners.get(i));
            if (d < bestDist) {
                bestDist = d;
                bestIdx = i;
            }
        }
        return bestIdx;
    }

    // clockwise indices from sIdx to eIdx
    private List<Integer> indicesClockwise(int sIdx, int eIdx, int n) {
        List<Integer> path = new ArrayList<>();
        int i = sIdx;
        while (true) {
            path.add(i);
            if (i == eIdx) break;
            i = (i + 1) % n;
        }
        return path;
    }

    // counter-clockwise indices from sIdx to eIdx
    private List<Integer> indicesCounterClockwise(int sIdx, int eIdx, int n) {
        List<Integer> path = new ArrayList<>();
        int i = sIdx;
        while (true) {
            path.add(i);
            if (i == eIdx) break;
            i = (i - 1 + n) % n;
        }
        return path;
    }

    // distance travelled from start corner
    private double borderLength(List<Integer> indices, List<LngLat> corners) {
        double sum = 0.0;
        for (int i = 1; i < indices.size(); i++) {
            LngLat a = corners.get(indices.get(i - 1));
            LngLat b = corners.get(indices.get(i));
            sum += euclidean(a, b);
        }
        return sum;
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

        double validAngle = Math.round(angleDegrees / 22.5) * 22.5;
        // Potential edge case
        if (validAngle == 360) {
            validAngle = 0;
        }
        return validAngle;
    }
}
