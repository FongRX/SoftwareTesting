package uk.ac.ed.acp.cw2.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import uk.ac.ed.acp.cw2.data.LngLat;

/**
 * Represents a drone service point (base station) as provided by the ILP REST service.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record ServicePointDto(
        @JsonProperty("id") int id,
        @JsonProperty("name") String name,
        @JsonProperty("location") LngLatAlt location
) {
    public record LngLatAlt(Double lng, Double lat, Double alt) {
    }
}
