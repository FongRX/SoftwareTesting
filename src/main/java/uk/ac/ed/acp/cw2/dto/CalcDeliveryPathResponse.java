package uk.ac.ed.acp.cw2.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import uk.ac.ed.acp.cw2.data.LngLat;

import java.util.List;

public record CalcDeliveryPathResponse(
        @JsonProperty("totalCost") double totalCost,
        @JsonProperty("totalMoves") Integer totalMoves,
        @JsonProperty("dronePaths") List<DronePathDto> dronePaths
) {

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record DronePathDto(
            @JsonProperty("droneId") String droneId,
            @JsonProperty("deliveries") List<DeliveryDto> deliveries
    ) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record DeliveryDto(
            @JsonProperty("deliveryId") Integer deliveryId,  // MedDispatchRec id
            @JsonProperty("flightPath") List<LngLat> flightPath
    ) {
    }
}
