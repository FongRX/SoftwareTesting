package uk.ac.ed.acp.cw2.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Represents a single drone as provided by the ILP REST service.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record DroneDto(
        @JsonProperty("name")
        String name,
        @JsonProperty("id")
        String id,
        @JsonProperty("capability")
        Capability capability
) {
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Capability(
            @JsonProperty("cooling") boolean cooling,
            @JsonProperty("heating") boolean heating,
            @JsonProperty("capacity") double capacity,
            @JsonProperty("maxMoves") int maxMoves,
            @JsonProperty("costPerMove") double costPerMove,
            @JsonProperty("costInitial") double costInitial,
            @JsonProperty("costFinal") double costFinal
    ) {}
}
