package uk.ac.ed.acp.cw2.service;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import uk.ac.ed.acp.cw2.dto.DroneDto;
import uk.ac.ed.acp.cw2.dto.DroneForServicePointDto;
import uk.ac.ed.acp.cw2.dto.RestrictedAreaDto;
import uk.ac.ed.acp.cw2.dto.ServicePointDto;

import java.util.Arrays;
import java.util.List;

@Service
public class IlpDataService {

    private final RestTemplate restTemplate;
    private final String ilpEndpoint;

    public IlpDataService(RestTemplate restTemplate,
                          @Qualifier("ilpEndpoint") String ilpEndpoint) {
        this.restTemplate = restTemplate;
        this.ilpEndpoint = ilpEndpoint;
    }

    public List<DroneDto> getDrones() {
        String url = ilpEndpoint + "drones";
        try {
            DroneDto[] drones = restTemplate.getForObject(url, DroneDto[].class);
            return Arrays.asList(drones);
        } catch (Exception e) {
            return List.of();
        }
    }

    public List<DroneForServicePointDto> getDronesForServicePoints() {
        String url = ilpEndpoint + "drones-for-service-points";
        try {
            DroneForServicePointDto[] dronesForServicePoints =
                    restTemplate.getForObject(url, DroneForServicePointDto[].class);
            return List.of(dronesForServicePoints);
        } catch (Exception e) {
            return List.of();
        }
    }
    public List<ServicePointDto> getServicePoints() {
        try {
            String url = ilpEndpoint + "service-points";
            ServicePointDto[] servicePoints =
                    restTemplate.getForObject(url, ServicePointDto[].class);
            return List.of(servicePoints);
        } catch (Exception e) {
            return List.of();
        }
    }
    public List<RestrictedAreaDto> getRestrictedAreas() {
        try {
            String url = ilpEndpoint + "restricted-areas";
            RestrictedAreaDto[] restrictedAreas =
                    restTemplate.getForObject(url, RestrictedAreaDto[].class);
            return List.of(restrictedAreas);
        } catch (Exception e) {
            return List.of();
        }
    }
}
