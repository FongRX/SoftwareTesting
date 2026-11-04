package uk.ac.ed.acp.cw2.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import uk.ac.ed.acp.cw2.data.LngLat;
import uk.ac.ed.acp.cw2.data.Region;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("GeometryService Tests")
class GeometryServiceTest {

    private GeometryService geometryService;

    @BeforeEach
    void setUp() {
        geometryService = new GeometryService();
    }

    /** Closed square: (0,0) → (2,0) → (2,2) → (0,2) → (0,0) */
    private ArrayList<LngLat> closedSquare() {
        return new ArrayList<>(List.of(
                new LngLat(0.0, 0.0),
                new LngLat(2.0, 0.0),
                new LngLat(2.0, 2.0),
                new LngLat(0.0, 2.0),
                new LngLat(0.0, 0.0)
        ));
    }

    /** Open square path (no repeated first vertex). */
    private ArrayList<LngLat> openSquarePath() {
        return new ArrayList<>(List.of(
                new LngLat(0.0, 0.0),
                new LngLat(2.0, 0.0),
                new LngLat(2.0, 2.0),
                new LngLat(0.0, 2.0)
        ));
    }

    // ----------------- hasAtLeastThreeVertices -----------------

    @Test
    @DisplayName("hasAtLeastThreeVertices: false for size ≤ 3")
    void hasAtLeastThreeVertices_falseForThreeOrLess() {
        ArrayList<LngLat> two = new ArrayList<>(List.of(
                new LngLat(0.0, 0.0),
                new LngLat(1.0, 0.0)
        ));
        ArrayList<LngLat> three = new ArrayList<>(List.of(
                new LngLat(0.0, 0.0),
                new LngLat(1.0, 0.0),
                new LngLat(1.0, 1.0)
        ));
        assertFalse(geometryService.hasAtLeastThreeVertices(two));
        assertFalse(geometryService.hasAtLeastThreeVertices(three));
    }

    @Test
    @DisplayName("hasAtLeastThreeVertices: true for size > 3 (i.e., ≥ 4)")
    void hasAtLeastThreeVertices_trueForFourOrMore() {
        assertTrue(geometryService.hasAtLeastThreeVertices(openSquarePath()));   // size 4
        assertTrue(geometryService.hasAtLeastThreeVertices(closedSquare()));     // size 5 (closed)
    }

    // ----------------- isClosed -----------------

    @Test
    @DisplayName("isClosed: true when first and last vertices are identical")
    void isClosed_true() {
        assertTrue(geometryService.isClosed(closedSquare()));
    }

    @Test
    @DisplayName("isClosed: false when last vertex differs from first")
    void isClosed_false() {
        assertFalse(geometryService.isClosed(openSquarePath()));
    }

    // ----------------- IsIntersects -----------------

    @Test
    @DisplayName("IsIntersects: returns true")
    void isIntersects_trueWhenSegmentsCross() {
        // Line1 (-1,1) → (3,1)
        LngLat line1start = new LngLat(-1.0, 1.0);
        LngLat line1end   = new LngLat( 3.0, 1.0);

        // Line2 (0,0) → (0,2)
        LngLat line2start = new LngLat(0.0, 0.0);
        LngLat line2end = new LngLat(0.0, 2.0);

        assertTrue(geometryService.isIntersects(line1start, line1end, line2start, line2end));
    }

    @Test
    @DisplayName("IsIntersects: returns false")
    void isIntersects_falseWhenApart() {
        // (-1,3) → (3,3)
        LngLat line1start = new LngLat(-1.0, 3.0);
        LngLat line1end   = new LngLat( 3.0, 3.0);

        // (0,0) → (0,2)
        LngLat line2start = new LngLat(0.0, 0.0);
        LngLat line2end = new LngLat(0.0, 2.0);

        assertFalse(geometryService.isIntersects(line1start, line1end, line2start, line2end));
    }

    @Test
    @DisplayName("IsIntersects: returns true when lines are connected")
    void isIntersects_trueWhenConnected() {
        // (-1,3) → (3,3)
        LngLat line1start = new LngLat(-1.0, 3.0);
        LngLat line1end   = new LngLat( 3.0, 3.0);

        // (3,0) → (3,3)
        LngLat line2start = new LngLat(3.0, 0.0);
        LngLat line2end = new LngLat(3.0, 3.0);

        assertTrue(geometryService.isIntersects(line1start, line1end, line2start, line2end));
    }

    @Test
    @DisplayName("IsIntersects: returns true when a point is on the line")
    void isIntersects_trueWhenPointOnLine() {
        // Point (0,2)
        LngLat pointStart = new LngLat(0.0, 2.0);
        LngLat pointEnd   = new LngLat( 0.0, 2.0);

        // Line (0,0) -> (0,3)
        LngLat lineStart = new LngLat(0.0, 0.0);
        LngLat lineEnd = new LngLat(0.0, 3.0);

        assertTrue(geometryService.isIntersects(pointStart, pointEnd, lineStart, lineEnd));
    }

    // ----------------- isOnBorder -----------------
    @Test
    @DisplayName("onBorder (square): point on an edge")
    void onBorder_square_onHorizontalEdge() {
        ArrayList<LngLat> square = closedSquare();
        LngLat onEdge = new LngLat(1.0, 0.0); // between (0,0)-(2,0)
        assertTrue(geometryService.isOnBorder(onEdge, square));
    }

    @Test
    @DisplayName("onBorder (square): point at a vertex")
    void onBorder_square_onVertex() {
        ArrayList<LngLat> square = closedSquare();
        LngLat vertex = new LngLat(0.0, 0.0);
        assertTrue(geometryService.isOnBorder(vertex, square));
    }

    @Test
    @DisplayName("onBorder (square): clearly inside and off-edge")
    void onBorder_square_insideNotOnEdge() {
        ArrayList<LngLat> square = closedSquare();
        LngLat inside = new LngLat(1.0, 1.0);
        assertFalse(geometryService.isOnBorder(inside, square));
    }

    @Test
    @DisplayName("onBorder (square): clearly outside")
    void onBorder_square_outside() {
        ArrayList<LngLat> square = closedSquare();
        LngLat outside = new LngLat(3.0, 1.0);
        assertFalse(geometryService.isOnBorder(outside, square));
    }

    // ----------------- isInRegion -----------------

    @Test
    @DisplayName("isInRegion (square): clear inside & outside point")
    void isInRegion_square_basic() {
        ArrayList<LngLat> square = closedSquare();

        // Assume cast point always come from left bottom direction
        LngLat castPoint = new LngLat(-1.0, 0.0);
        LngLat inside   = new LngLat(  1.0, 1.0);
        LngLat outside  = new LngLat(  3.0, 1.0);

        assertTrue(geometryService.isInRegion(castPoint, inside, square));
        assertFalse(geometryService.isInRegion(castPoint, outside, square));
    }

    @Test
    @DisplayName("isInRegion (square): ray cast intersects vertex")
    void isInRegion_square_intersectVertex() {
        ArrayList<LngLat> square = closedSquare();

        LngLat castPoint = new LngLat(-10.0, -10.0);
        LngLat inside   = new LngLat(  1.0, 1.0);   // intersects (0,0)
        LngLat outside  = new LngLat(  3.0, 3.0);   // intersects (0,0) and (2,2)

        assertTrue(geometryService.isInRegion(castPoint, inside, square),
                "ray cast only intersects vertex once -> inside");
        assertFalse(geometryService.isInRegion(castPoint, outside, square),
                "ray cast intersects 2 vertices -> outside ");
    }

    @Test
    @DisplayName("isInRegion (square): ray cast overlaps an edge exactly")
    void isInRegion_square_intersectEdge() {
        ArrayList<LngLat> square = closedSquare();

        LngLat castPointBottom = new LngLat(-1.0, 0.0);
        LngLat castPointTop =  new LngLat(-1.0, 2.0);
        LngLat inside   = new LngLat(  1.0, 0.0);
        LngLat outsideBottom  = new LngLat(  3.0, 0.0);
        LngLat outsideTop  = new LngLat(  3.0, 2.0);

        //assertTrue(geometryService.isInRegion(castPoint, inside, square));
        assertFalse(geometryService.isInRegion(castPointBottom, outsideBottom, square));
        assertFalse(geometryService.isInRegion(castPointTop, outsideTop, square));
    }

    // ======= test movingDirection =======
    @Test
    @DisplayName("movingDirection: should return 0° for movement due East")
    void testMovingDirection_dueEast() {
        LngLat from = new LngLat(0.0, 0.0);
        LngLat to = new LngLat(1.0, 0.0);
        assertEquals(0.0, geometryService.movingDirection(from, to));
    }

    @Test
    @DisplayName("movingDirection: should return 90° for movement due North")
    void testMovingDirection_dueNorth() {
        LngLat from = new LngLat(0.0, 0.0);
        LngLat to = new LngLat(0.0, 1.0);
        assertEquals(90.0, geometryService.movingDirection(from, to));
    }

    @Test
    @DisplayName("movingDirection: should return 180° for movement due West")
    void testMovingDirection_dueWest() {
        LngLat from = new LngLat(0.0, 0.0);
        LngLat to = new LngLat(-1.0, 0.0);
        assertEquals(180.0, geometryService.movingDirection(from, to));
    }

    @Test
    @DisplayName("movingDirection: should return 270° for movement due South")
    void testMovingDirection_dueSouth() {
        LngLat from = new LngLat(0.0, 0.0);
        LngLat to = new LngLat(0.0, -1.0);
        assertEquals(270.0, geometryService.movingDirection(from, to));
    }

    @Test
    @DisplayName("movingDirection: should return 45° for movement to Northeast")
    void testMovingDirection_northeast() {
        LngLat from = new LngLat(0.0, 0.0);
        LngLat to = new LngLat(1.0, 1.0);
        assertEquals(45.0, geometryService.movingDirection(from, to));
    }

    @Test
    @DisplayName("movingDirection: should return 135° for movement to Northwest")
    void testMovingDirection_northwest() {
        LngLat from = new LngLat(0.0, 0.0);
        LngLat to = new LngLat(-1.0, 1.0);
        assertEquals(135.0, geometryService.movingDirection(from, to));
    }

    @Test
    @DisplayName("movingDirection: should return 225° for movement to Southwest")
    void testMovingDirection_southwest() {
        LngLat from = new LngLat(0.0, 0.0);
        LngLat to = new LngLat(-1.0, -1.0);
        assertEquals(225.0, geometryService.movingDirection(from, to));
    }

    @Test
    @DisplayName("movingDirection: should return 315° for movement to Southeast")
    void testMovingDirection_southeast() {
        LngLat from = new LngLat(0.0, 0.0);
        LngLat to = new LngLat(1.0, -1.0);
        assertEquals(315.0, geometryService.movingDirection(from, to));
    }

    @Test
    @DisplayName("movingDirection: should round to nearest 22.5° multiple")
    void testMovingDirection_roundingToNearest() {
        LngLat from = new LngLat(0.0, 0.0);

        // Slightly off from 45° should round to 45°
        LngLat to1 = new LngLat(1.0, 0.9);
        assertEquals(45.0, geometryService.movingDirection(from, to1));

        // Slightly off from 90° should round to 90°
        LngLat to2 = new LngLat(0.1, 1.0);
        assertEquals(90.0, geometryService.movingDirection(from, to2));
    }

    @Test
    @DisplayName("movingDirection: should work with non-origin starting points")
    void testMovingDirection_nonOriginStart() {
        LngLat from1 = new LngLat(5.0, 5.0);
        LngLat to1 = new LngLat(6.0, 5.0);
        assertEquals(0.0, geometryService.movingDirection(from1, to1));

        LngLat from2 = new LngLat(-3.0, -2.0);
        LngLat to2 = new LngLat(-3.0, -1.0);
        assertEquals(90.0, geometryService.movingDirection(from2, to2));

        LngLat from3 = new LngLat(10.0, 20.0);
        LngLat to3 = new LngLat(9.0, 20.0);
        assertEquals(180.0, geometryService.movingDirection(from3, to3));
    }

    @Test
    @DisplayName("movingDirection: should handle edge case near 360°/0° boundary")
    void testMovingDirection_nearZeroBoundary() {
        LngLat from = new LngLat(0.0, 0.0);

        // Angle very close to 360° should wrap to 0°
        LngLat to1 = new LngLat(1.0, 0.01);
        assertEquals(0.0, geometryService.movingDirection(from, to1));

        LngLat to2 = new LngLat(1.0, -0.01);
        assertEquals(0.0, geometryService.movingDirection(from, to2));
    }

    @Test
    @DisplayName("movingDirection: should work with realistic Edinburgh coordinates")
    void testMovingDirection_realisticCoordinates() {
        // Appleton Tower to Informatics Forum (roughly east)
        LngLat appleton = new LngLat(-3.1867, 55.9445);
        LngLat forum = new LngLat(-3.1868, 55.9447);

        double direction = geometryService.movingDirection(appleton, forum);
        assertTrue(geometryService.isValidAngle(direction));
    }

    @Test
    @DisplayName("movingDirection: result should always be a valid angle")
    void testMovingDirection_alwaysReturnsValidAngle() {
        LngLat from = new LngLat(0.0, 0.0);

        // Test multiple random directions
        double[][] testPoints = {
                {1.5, 2.3}, {-0.5, 3.2}, {-2.1, -1.8},
                {3.0, -0.5}, {0.1, 0.1}, {-5.0, 5.0}
        };

        for (double[] point : testPoints) {
            LngLat to = new LngLat(point[0], point[1]);
            double result = geometryService.movingDirection(from, to);
            assertTrue(geometryService.isValidAngle(result),
                    "Direction to (" + point[0] + ", " + point[1] + ") should be valid, got " + result);
        }
    }

    @Test
    @DisplayName("computePath: direct path with no obstacles")
    void testComputePath_noObstacles_directPath() {
        LngLat start = new LngLat(0.0, 0.0);
        LngLat end = new LngLat(0.00045, 0.0);  // 3 steps away (0.00015 * 3)
        List<ArrayList<LngLat>> noObstacles = new ArrayList<>();

        List<LngLat> path = geometryService.computePath(start, end, noObstacles, 1000);

        assertNotNull(path);
        assertEquals(start, path.get(0));
        assertEquals(end, path.get(path.size() - 1));

        // Check that we're moving eastward
        assertTrue(path.get(2).lng() > start.lng(),
                "First move should be toward the east");

        // Each step should be 0.00015 in the east direction
        assertEquals(0.00015, path.get(1).lng() - start.lng(), 0.000001);
    }

    @Test
    @DisplayName("computePath: should start and end with correct positions")
    void testComputePath_correctStartAndEnd() {
        LngLat start = new LngLat(1.0, 1.0);
        LngLat end = new LngLat(1.00015, 1.0);  // Exactly 1 step away
        List<ArrayList<LngLat>> noObstacles = new ArrayList<>();

        List<LngLat> path = geometryService.computePath(start, end, noObstacles, 10000);

        assertEquals(start, path.get(0));
        assertTrue(geometryService.isClose(end, path.get(path.size() - 1)));
        System.out.println(path);
    }
    @Test
    @DisplayName("computePath: should navigate around George Square Area")
    void testComputePath_georgeSquareObstacle() {
        // Start point
        LngLat start = new LngLat(-3.18635807889864, 55.9446806670849);

        // End point
        LngLat end = new LngLat(-3.1903, 55.9434);

        // George Square Area obstacle
        ArrayList<LngLat> georgeSquareVertices = new ArrayList<>();
        georgeSquareVertices.add(new LngLat(-3.19057881832123, 55.9440241257753));  // NW
        georgeSquareVertices.add(new LngLat(-3.18998873233795, 55.9428465054091));  // SW
        georgeSquareVertices.add(new LngLat(-3.1870973110199, 55.9432881172426));   // SE
        georgeSquareVertices.add(new LngLat(-3.18768203258514, 55.9444777403937));  // NE
        georgeSquareVertices.add(new LngLat(-3.19057881832123, 55.9440241257753));  // Close polygon

        List<ArrayList<LngLat>> obstacles = new ArrayList<>();
        obstacles.add(georgeSquareVertices);

        // Compute path
        List<LngLat> path = geometryService.computePath(start, end, obstacles, 2000);

        assertNotNull(path, "Path should not be null");
        System.out.println("Path length: " + path.size());
        System.out.println("Path: " + path);

        // Verify we have a path
        assertTrue(path.size() > 0, "Path should contain at least one point");

        // Verify start position
        assertEquals(start, path.get(0), "Path should start at start position");

        // Verify no point in path is inside George Square Area
        Region georgeSquare = new Region("George Square Area", georgeSquareVertices);
        for (int i = 0; i < path.size(); i++) {
            assertFalse(
                    geometryService.isInRegion(georgeSquare.getOutsidePoint(), path.get(i), georgeSquareVertices),
                    "Path point " + i + " at " + path.get(i) + " should not be inside George Square Area"
            );
        }

        // Verify we reached the destination (or got close)
        LngLat finalPosition = path.get(path.size() - 1);
        assertTrue(
                geometryService.isClose(end, finalPosition),
                "Final position " + finalPosition + " should be close to destination " + end
        );

        // Additional verification: path should make progress toward destination
        assertTrue(path.size() > 2, "Path should have multiple steps to navigate around obstacle");
    }

    @Test
    @DisplayName("computePath: should navigate around single obstacle")
    void testComputePath_singleObstacle() {
        LngLat start = new LngLat(0.0, 0.0);
        LngLat end = new LngLat(0.00063, 0.0);  // 4 steps east

        // Create obstacle blocking direct path
        ArrayList<LngLat> obstacleVertices = new ArrayList<>();
        obstacleVertices.add(new LngLat(0.00020, -0.00015));  // SW
        obstacleVertices.add(new LngLat(0.00040, -0.00015));  // SE
        obstacleVertices.add(new LngLat(0.00040, 0.00015));   // NE
        obstacleVertices.add(new LngLat(0.00020, 0.00015));   // NW
        obstacleVertices.add(new LngLat(0.00020, -0.00015));  // SW

        List<ArrayList<LngLat>> obstacles = new ArrayList<>();
        obstacles.add(obstacleVertices);

        List<LngLat> path = geometryService.computePath(start, end, obstacles, 2000);

        System.out.println(path);

        // Verify no point in path is inside the obstacle
        Region obstacle = new Region("obstacle", obstacleVertices);
        for (int i = 0; i < path.size() - 1; i++) {
            assertFalse(geometryService.isInRegion(obstacle.getOutsidePoint(), path.get(i), obstacleVertices),
                    "Path point " + i + " at " + path.get(i) + " should not be inside obstacle");
        }
        // Verify we reached the destination
        assertTrue(geometryService.isClose(end, path.get(path.size() - 1)));
    }

    @Test
    @DisplayName("computePath: should handle starting position already close to end")
    void testComputePath_alreadyClose() {
        LngLat start = new LngLat(0.0, 0.0);
        LngLat end = new LngLat(0.00010, 0.0);  // Within 0.00015 threshold
        List<ArrayList<LngLat>> noObstacles = new ArrayList<>();

        List<LngLat> path = geometryService.computePath(start, end, noObstacles, 1000);

        assertTrue(geometryService.isClose(end, path.get(path.size() - 1)));
    }

    @Test
    @DisplayName("computePath: should handle multiple obstacles")
    void testComputePath_multipleObstacles() {
        LngLat start = new LngLat(0.0, 0.0);
        LngLat end = new LngLat(0.00090, 0.0);

        // First obstacle
        ArrayList<LngLat> obstacle1 = new ArrayList<>();
        obstacle1.add(new LngLat(0.00015, -0.00010));
        obstacle1.add(new LngLat(0.00030, -0.00010));
        obstacle1.add(new LngLat(0.00030, 0.00010));
        obstacle1.add(new LngLat(0.00015, 0.00010));
        obstacle1.add(new LngLat(0.00015, -0.00010));

        // Second obstacle
        ArrayList<LngLat> obstacle2 = new ArrayList<>();
        obstacle2.add(new LngLat(0.00060, -0.00010));
        obstacle2.add(new LngLat(0.00075, -0.00010));
        obstacle2.add(new LngLat(0.00075, 0.00010));
        obstacle2.add(new LngLat(0.00060, 0.00010));
        obstacle2.add(new LngLat(0.00060, -0.00010));

        List<ArrayList<LngLat>> obstacles = new ArrayList<>();
        obstacles.add(obstacle1);
        obstacles.add(obstacle2);

        List<LngLat> path = geometryService.computePath(start, end, obstacles, 1000);

        // Verify no point in path is inside the obstacle
        Region obstacle = new Region("obstacle", obstacle2);
        for (int i = 0; i < path.size() - 1; i++) {
            assertFalse(geometryService.isInRegion(obstacle.getOutsidePoint(), path.get(i), obstacle2),
                    "Path point " + i + " at " + path.get(i) + " should not be inside obstacle");
        }

        assertTrue(geometryService.isClose(end, path.get(path.size() - 1)));
    }

    @Test
    @DisplayName("computePath: should handle diagonal movement")
    void testComputePath_diagonalPath() {
        LngLat start = new LngLat(0.0, 0.0);
        LngLat end = new LngLat(0.00030, 0.00030);  // Northeast
        List<ArrayList<LngLat>> noObstacles = new ArrayList<>();

        List<LngLat> path = geometryService.computePath(start, end, noObstacles, 10);

        assertNotNull(path);
        assertTrue(path.size() >= 4);  // Hover + moves + final
        assertTrue(geometryService.isClose(end, path.get(path.size() - 1)));
    }
}
