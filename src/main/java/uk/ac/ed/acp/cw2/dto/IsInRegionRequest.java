package uk.ac.ed.acp.cw2.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Builder;
import lombok.extern.jackson.Jacksonized;
import uk.ac.ed.acp.cw2.data.LngLat;
import uk.ac.ed.acp.cw2.data.Region;

@Jacksonized
@Builder
@JsonIgnoreProperties(ignoreUnknown = true)
public record IsInRegionRequest(LngLat position, Region region) {}