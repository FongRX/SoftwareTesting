package uk.ac.ed.acp.cw2.dto;

import java.util.List;

public record DeliveryPlanResult(
        double totalCost,
        List<PlannedDelivery> deliveries
) {
    public record PlannedDelivery(
            int deliveryId,
            String droneId,
            String date,
            String time,
            String weatherLevel,  // "good", "caution", "bad" or null
            String message
    ) {}

}