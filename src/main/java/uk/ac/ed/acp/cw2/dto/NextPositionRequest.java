package uk.ac.ed.acp.cw2.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Builder;
import lombok.extern.jackson.Jacksonized;
import uk.ac.ed.acp.cw2.data.LngLat;

@Jacksonized
@Builder
@JsonIgnoreProperties(ignoreUnknown = true)
public record NextPositionRequest(
        LngLat start,
        Double angle
) {}