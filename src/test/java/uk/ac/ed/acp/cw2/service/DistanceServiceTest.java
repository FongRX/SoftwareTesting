package uk.ac.ed.acp.cw2.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import uk.ac.ed.acp.cw2.data.LngLat;

import static org.junit.jupiter.api.Assertions.*;

class DistanceServiceTest {

    private GeometryService geometryService;

    @BeforeEach
    void setUp() {
        geometryService = new GeometryService();
    }

    @Test
    @DisplayName("Distance of Same Point")
    void testEuclidean_samePoint_returnsZero() {
        LngLat p1 = new LngLat(10.0, 20.0);
        LngLat p2 = new LngLat(10.0, 20.0);

        double result = geometryService.euclidean(p1, p2);

        assertEquals(0.0, result, 1e-9, "Distance between same points should be zero");
    }

    @Test
    @DisplayName("Distance of Two Valid Points")
    void testEuclidean_differentPoints_correctDistance() {
        LngLat p1 = new LngLat(0.0, 0.0);
        LngLat p2 = new LngLat(3.0, 4.0);

        double result = geometryService.euclidean(p1, p2);

        assertEquals(5.0, result, 1e-9, "Distance between (0,0) and (3,4) should be 5");
    }

    @Test
    @DisplayName("Is Close (< 0.00015)")
    void testIsClose_trueWhenDistanceLessThanMoveLength() {
        LngLat p1 = new LngLat(0.0, 0.0);
        LngLat p2 = new LngLat(0.00014, 0.0);

        boolean result = geometryService.isClose(p1, p2);

        assertTrue(result, "Should be close if distance < MOVE_LENGTH");
    }
    @Test
    @DisplayName("Is Close (Edge case: 0.0.00014999999)")
    void testIsClose_trueEdgeCase() {
        LngLat p1 = new LngLat(0.0, 0.0);
        LngLat p2 = new LngLat(0.00014999999, 0.0);

        boolean result = geometryService.isClose(p1, p2);

        assertTrue(result, "Should be close");
    }
    @Test
    @DisplayName("Not Close (Edge case: 0.0.000149999999)")
    void testIsClose_falseEdgeCase() {
        LngLat p1 = new LngLat(0.0, 0.0);
        LngLat p2 = new LngLat(0.000149999999, 0.0);

        boolean result = geometryService.isClose(p1, p2);

        assertFalse(result, "Should not be close");
    }

    @Test
    @DisplayName("Not Close (= 0.00015)")
    void testIsClose_whenDistanceExactMoveLength() {
        LngLat p1 = new LngLat(0.0, 0.0);
        LngLat p2 = new LngLat(0.00015, 0.0);

        boolean result = geometryService.isClose(p1, p2);

        assertFalse(result, "Should not be close if distance = MOVE_LENGTH");
    }
    @Test
    @DisplayName("Not Close (= 0.00015), higher magnitude")
    void testIsClose_whenDistanceExactMoveLengthHigherMagnitude() {
        LngLat p1 = new LngLat(10.0, 0.0);
        LngLat p2 = new LngLat(10.00015, 0.0);

        boolean result = geometryService.isClose(p1, p2);

        assertFalse(result, "Should not be close if distance = MOVE_LENGTH");
    }


    @Test
    @DisplayName("Not Close (> 0.00015)")
    void testIsClose_falseWhenDistanceGreaterThanMoveLength() {
        LngLat p1 = new LngLat(0.0, 0.0);
        LngLat p2 = new LngLat(10.0, 10.0);

        boolean result = geometryService.isClose(p1, p2);

        assertFalse(result, "Should not be close if distance >= MOVE_LENGTH");
    }
}
