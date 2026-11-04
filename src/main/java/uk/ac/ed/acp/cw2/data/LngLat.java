package uk.ac.ed.acp.cw2.data;
import com.fasterxml.jackson.annotation.JsonIgnore;
public record LngLat(Double  lng, Double lat) {
    /**
     * Checks if the longitude value is within the valid range of -180° to 180°.
     *
     * @return true if longitude is valid, false otherwise
     */
    @JsonIgnore
    public boolean isValidLng() {
        return lng != null && lng >= -180 && lng <= 180;
    }

    /**
     * Checks if the latitude value is within the valid range of -90° to 90°.
     *
     * @return true if latitude is valid, false otherwise
     */
    @JsonIgnore
    public boolean isValidLat() {
        return lat != null && lat >= -90 && lat <= 90;
    }

    /**
     * Checks if both longitude and latitude are within valid ranges.
     *
     * @return true if both longitude and latitude are valid, false otherwise
     */
    @JsonIgnore
    public boolean isValid() {
        return isValidLng() && isValidLat();
    }
}