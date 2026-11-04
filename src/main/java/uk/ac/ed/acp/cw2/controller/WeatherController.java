package uk.ac.ed.acp.cw2.controller;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.*;
import uk.ac.ed.acp.cw2.data.DailyFlightSlot;
import uk.ac.ed.acp.cw2.dto.DeliveryPlanResult;
import uk.ac.ed.acp.cw2.dto.MedDispatchRec;
import uk.ac.ed.acp.cw2.service.WeatherService;

import java.util.List;

@RestController()
@RequestMapping("/api/v1")
public class WeatherController {
    private static final Logger logger = LoggerFactory.getLogger(WeatherService.class);
     private final WeatherService weatherService;

    public WeatherController(WeatherService weatherService) {
        this.weatherService = weatherService;
    }

    @GetMapping("/weather/weeklyFlightSlots")
    public List<DailyFlightSlot> getWeeklyFlightPlan() {
        logger.info("GET /api/v1/weather/weeklyFlightSlots");
        return weatherService.getWeeklyFlightPlan();
    }

    @PostMapping("/calcDeliveryPlan")
    public DeliveryPlanResult calcDeliveryPlan(@RequestBody List<MedDispatchRec> requests) {
        logger.info("POST /api/v1/calcDeliveryPlan");
        return weatherService.planDeliveries(requests);
    }
}
