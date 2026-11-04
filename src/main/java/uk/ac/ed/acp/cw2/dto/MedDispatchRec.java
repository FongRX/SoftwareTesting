package uk.ac.ed.acp.cw2.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDate;
import java.time.LocalTime;

/**
 * Represents a medicine dispatch record (MedDispatchRec) as defined in the ILP CW2 specification.
 * Each record describes one required medical delivery, including capacity and optional constraints.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record MedDispatchRec(
        @JsonProperty("id") Integer id,
        @JsonProperty("date") LocalDate date,
        @JsonProperty("time") LocalTime time,
        @JsonProperty("requirements") Requirements requirements,
        @JsonProperty("delivery") Delivery delivery
) {
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Requirements(
            @JsonProperty("capacity") Double capacity,
            @JsonProperty("cooling") boolean cooling,
            @JsonProperty("heating") boolean heating,
            @JsonProperty("maxCost") Double maxCost,
            @JsonProperty("urgent") Boolean urgent
    ) {}
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record Delivery(
            @JsonProperty("lng") Double lng,
            @JsonProperty("lat") Double lat
    ) {}
}