package uk.ac.ed.acp.cw2.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import uk.ac.ed.acp.cw2.data.LngLat;

import static org.junit.jupiter.api.Assertions.*;

@DisplayName("MovementService Tests")
class MovementServiceTest {

    private GeometryService geometryService;

    @BeforeEach
    void setUp() {
        geometryService = new GeometryService();
    }

    @Test
    @DisplayName("nextPosition: angle 0° should move east (increase longitude)")
    void testNextPosition_zeroAngle_movesEast() {
        LngLat start = new LngLat(0.0, 0.0);
        LngLat next = geometryService.nextPosition(start, 0.0);

        assertEquals(GeometryService.MOVE_LENGTH, next.lng(), 1e-9);
        assertEquals(0.0, next.lat(), 1e-9);
    }

    @Test
    @DisplayName("nextPosition: angle 90° should move north (increase latitude)")
    void testNextPosition_ninetyDegrees_movesNorth() {
        LngLat start = new LngLat(0.0, 0.0);
        LngLat next = geometryService.nextPosition(start, 90.0);

        assertEquals(0.0, next.lng(), 1e-9);
        assertEquals(GeometryService.MOVE_LENGTH, next.lat(), 1e-9);
    }

    @Test
    @DisplayName("nextPosition: angle 180° should move west (decrease longitude)")
    void testNextPosition_oneEightyDegrees_movesWest() {
        LngLat start = new LngLat(0.0, 0.0);
        LngLat next = geometryService.nextPosition(start, 180.0);

        assertEquals(-GeometryService.MOVE_LENGTH, next.lng(), 1e-9);
        assertEquals(0.0, next.lat(), 1e-9);
    }

    @Test
    @DisplayName("nextPosition: angle 270° should move south (decrease latitude)")
    void testNextPosition_twoSeventyDegrees_movesSouth() {
        LngLat start = new LngLat(0.0, 0.0);
        LngLat next = geometryService.nextPosition(start, 270.0);

        assertEquals(0.0, next.lng(), 1e-9);
        assertEquals(-GeometryService.MOVE_LENGTH, next.lat(), 1e-9);
    }


    @Test
    @DisplayName("isValidAngle: should return true for valid multiples of 22.5°")
    void testIsValidAngle_validAngles() {
        assertTrue(geometryService.isValidAngle(0.0));
        assertTrue(geometryService.isValidAngle(22.5));
        assertTrue(geometryService.isValidAngle(180.0));
        assertTrue(geometryService.isValidAngle(337.5));
    }

    @Test
    @DisplayName("isValidAngle: should return false for non-multiples of 22.5°")
    void testIsValidAngle_invalidAngles_notMultipleOf22_5() {
        assertFalse(geometryService.isValidAngle(10.0));
        assertFalse(geometryService.isValidAngle(45.1));
        assertFalse(geometryService.isValidAngle(359.0));
    }

    @Test
    @DisplayName("isValidAngle: should return false for out-of-range values (<0 or ≥360)")
    void testIsValidAngle_invalidAngles_outOfRange() {
        assertFalse(geometryService.isValidAngle(-1.0));
        assertFalse(geometryService.isValidAngle(360.0));
        assertFalse(geometryService.isValidAngle(999.0));
    }
}
