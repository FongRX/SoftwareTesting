package uk.ac.ed.acp.cw2.data;

import java.util.List;

public record DailyFlightSlot(
        String date,
        List<FlightSlot> slots) {
    public record FlightSlot(
            String time,
            String label,         // "Good to fly", "Caution", "Bad"
            String level,
            double temperature,
            double windSpeed,
            double precipitation) {

    }
}