package uk.ac.ed.acp.cw2.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.List;

/**
 * which drones are available at which service point and when.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record DroneForServicePointDto(

        @JsonProperty("servicePointId")
        int servicePointId,

        @JsonProperty("drones")
        List<DroneAvailability> drones
) {

    /**
     * One drone entry with its availability windows.
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    public record DroneAvailability(

            @JsonProperty("id")
            String id,

            @JsonProperty("availability")
            List<AvailabilitySlot> availability
    ) {
        /**
         * interval for a given weekday.
         */
        @JsonInclude(JsonInclude.Include.NON_NULL)
        public record AvailabilitySlot(

                @JsonProperty("dayOfWeek")
                DayOfWeek dayOfWeek,

                @JsonProperty("from")
                LocalTime from,

                @JsonProperty("until")
                LocalTime until
        ) {}
    }
}
