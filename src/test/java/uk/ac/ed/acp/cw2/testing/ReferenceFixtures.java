package uk.ac.ed.acp.cw2.testing;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.converter.json.Jackson2ObjectMapperBuilder;
import uk.ac.ed.acp.cw2.dto.DroneDto;
import uk.ac.ed.acp.cw2.dto.DroneForServicePointDto;
import uk.ac.ed.acp.cw2.dto.MedDispatchRec;
import uk.ac.ed.acp.cw2.dto.RestrictedAreaDto;
import uk.ac.ed.acp.cw2.dto.ServicePointDto;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import uk.ac.ed.acp.cw2.service.IlpDataService;

public final class ReferenceFixtures {
    private static final ObjectMapper JSON = Jackson2ObjectMapperBuilder.json().build();

    private ReferenceFixtures() {}

    public static <T> List<T> read(String file, Class<T[]> type) throws IOException {
        return List.of(JSON.readValue(bytes(file), type));
    }

    public static byte[] bytes(String file) throws IOException {
        try (InputStream input = ReferenceFixtures.class.getResourceAsStream("/ilp-fixtures/" + file)) {
            return Objects.requireNonNull(input, "Missing test fixture: " + file).readAllBytes();
        }
    }

    public static String text(String file) throws IOException {
        return new String(bytes(file), StandardCharsets.UTF_8);
    }

    public static List<MedDispatchRec> singleDelivery() throws IOException {
        return read("single-delivery.json", MedDispatchRec[].class);
    }

    public static List<RestrictedAreaDto> regions() throws IOException {
        return read("restricted-areas.json", RestrictedAreaDto[].class);
    }

    public static IlpDataService mockData() throws IOException {
        IlpDataService data = mock(IlpDataService.class);
        when(data.getDrones()).thenReturn(read("drones.json", DroneDto[].class));
        when(data.getDronesForServicePoints())
                .thenReturn(read("drones-for-service-points.json", DroneForServicePointDto[].class));
        when(data.getServicePoints()).thenReturn(read("service-points.json", ServicePointDto[].class));
        when(data.getRestrictedAreas()).thenReturn(regions());
        return data;
    }
}
