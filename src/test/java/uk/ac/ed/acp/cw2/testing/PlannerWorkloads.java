package uk.ac.ed.acp.cw2.testing;

import uk.ac.ed.acp.cw2.dto.MedDispatchRec;
import uk.ac.ed.acp.cw2.dto.RestrictedAreaDto;

import java.io.IOException;
import java.util.List;
import java.util.stream.IntStream;

import static uk.ac.ed.acp.cw2.testing.DispatchFixtures.MONDAY;
import static uk.ac.ed.acp.cw2.testing.DispatchFixtures.NOON;
import static uk.ac.ed.acp.cw2.testing.DispatchFixtures.dispatch;
import static uk.ac.ed.acp.cw2.testing.RouteChecks.rectangle;

/** Inputs shared by the timing worker and the planner's correctness regressions. */
public record PlannerWorkloads(List<MedDispatchRec> dispatches, List<RestrictedAreaDto> regions) {
    public static PlannerWorkloads standard(int size) throws IOException {
        return new PlannerWorkloads(reachableDispatches(size, false), ReferenceFixtures.regions());
    }

    public static PlannerWorkloads withObstacles() {
        var regions = List.of(
                rectangle(91, .00012, -.00002, .00017, .00002),
                rectangle(92, .00043, -.00024, .00056, -.00008),
                rectangle(93, .00061, .00011, .00073, .00035));
        return new PlannerWorkloads(reachableDispatches(20, true), regions);
    }

    public static PlannerWorkloads outOfRange() throws IOException {
        var request = dispatch(1, MONDAY, NOON, 1.0, true, false, null, .1, 0.0);
        return new PlannerWorkloads(List.of(request), ReferenceFixtures.regions());
    }

    private static List<MedDispatchRec> reachableDispatches(int size, boolean varyLatitude) {
        return IntStream.range(0, size)
                .mapToObj(i -> dispatch(i + 1, MONDAY, NOON.plusMinutes(i), 1.0, true, false, null,
                        .0002 + (i % 5) * .00015, varyLatitude ? (i % 3 - 1) * .00004 : 0.0))
                .toList();
    }
}
