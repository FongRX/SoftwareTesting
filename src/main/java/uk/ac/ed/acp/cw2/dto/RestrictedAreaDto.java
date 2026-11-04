package uk.ac.ed.acp.cw2.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import uk.ac.ed.acp.cw2.data.LngLat;

import java.util.ArrayList;

public record RestrictedAreaDto(
        @JsonProperty("name") String name,
        @JsonProperty("id") int id,
        @JsonProperty("limits") Limits limits,
        @JsonProperty("vertices") ArrayList<LngLat> vertices
) {
    public record Limits(
            @JsonProperty("lower") double lower,
            @JsonProperty("upper") double upper
    ) {}
}
