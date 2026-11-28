package uk.ac.ed.acp.cw2.performance;

import uk.ac.ed.acp.cw2.data.LngLat;
import uk.ac.ed.acp.cw2.dto.RestrictedAreaDto;
import uk.ac.ed.acp.cw2.service.DeliveryService;
import uk.ac.ed.acp.cw2.service.DroneService;
import uk.ac.ed.acp.cw2.service.GeometryService;
import uk.ac.ed.acp.cw2.testing.PlannerWorkloads;
import uk.ac.ed.acp.cw2.testing.ReferenceFixtures;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;
import static uk.ac.ed.acp.cw2.testing.PlanChecks.assertCompletedSafely;
import static uk.ac.ed.acp.cw2.testing.RouteChecks.*;

public final class PlannerTimingWorker {
    static final long LIMIT_SECONDS = 30;
    static final int SAMPLES = 4;

    private PlannerTimingWorker() {}

    public static void main(String[] args) throws Exception {
        String workload = args[0];
        System.out.printf("M01 workload=%s java=%s vm=%s os=%s arch=%s processors=%d%n",
                workload, System.getProperty("java.version"), System.getProperty("java.vm.name"),
                System.getProperty("os.name"), System.getProperty("os.arch"),
                Runtime.getRuntime().availableProcessors());
        boolean valid;
        try (var watchdog = new ScheduledThreadPoolExecutor(1)) {
            watchdog.setRemoveOnCancelPolicy(true);
            valid = workload.equals("geometry-small") ? measureGeometry(watchdog)
                    : measurePlanner(workload, watchdog);
        }
        if (!valid) {
            System.exit(1);
        }
    }

    private static boolean measureGeometry(ScheduledThreadPoolExecutor watchdog) {
        var geometry = new GeometryService();
        var start = new LngLat(0.0, 0.0);
        var end = new LngLat(.0003, 0.0);
        var areas = List.of(rectangle(1, .00006, .00006, .00011, .00012));
        var polygons = areas.stream().map(RestrictedAreaDto::vertices).toList();
        return measure("geometry-small", watchdog, SAMPLES,
                () -> geometry.computePath(start, end, polygons, 20),
                path -> {
                    assertEquals(start, path.getFirst());
                    assertEquals(end, path.getLast());
                    assertClear("geometry-small", path, areas);
                });
    }

    private static boolean measurePlanner(String workload, ScheduledThreadPoolExecutor watchdog) throws Exception {
        var data = ReferenceFixtures.mockData();
        var geometry = new GeometryService();
        var planner = new DeliveryService(data, new DroneService(data, geometry), geometry);
        boolean unreachable = workload.equals("planner-unreachable");
        var fixture = switch (workload) {
            case "planner-1" -> PlannerWorkloads.standard(1);
            case "planner-20" -> PlannerWorkloads.standard(20);
            case "planner-100" -> PlannerWorkloads.standard(100);
            case "planner-obstacles" -> PlannerWorkloads.withObstacles();
            case "planner-unreachable" -> PlannerWorkloads.outOfRange();
            default -> throw new IllegalArgumentException("Unknown workload: " + workload);
        };
        var input = fixture.dispatches();
        var areas = fixture.regions();
        when(data.getRestrictedAreas()).thenReturn(areas);
        System.out.printf("M01 workload=%s dispatches=%d regions=%d%n", workload, input.size(), areas.size());
        return measure(workload, watchdog, unreachable ? 1 : SAMPLES, () -> planner.calcDeliveryPath(input),
                plan -> {
                    if (unreachable) {
                        assertTrue(plan.dronePaths().stream().flatMap(route -> route.deliveries().stream())
                                .noneMatch(leg -> leg.deliveryId() != null),
                                "planner assigned a destination beyond the drone's movement range");
                    } else {
                        assertTrue(plan.totalCost() > 0 && plan.totalMoves() > 0);
                        assertTrue(plan.dronePaths().stream().allMatch(route -> route.droneId().equals("cooler")));
                        assertCompletedSafely(plan, input, areas);
                    }
                });
    }

    private static <T> boolean measure(String workload, ScheduledThreadPoolExecutor watchdog, int samples,
                                       Supplier<T> operation, Consumer<T> validate) {
        boolean allValid = true;
        for (int run = 1; run <= samples; run++) {
            String label = "M01 workload=%s phase=%s run=%d"
                    .formatted(workload, run == 1 ? "initial" : "warm", run);
            var cutoff = watchdog.schedule(() -> {
                System.out.println(label + " timeout=true limit_seconds=" + LIMIT_SECONDS);
                System.out.flush();
                Runtime.getRuntime().halt(124);
            }, LIMIT_SECONDS, TimeUnit.SECONDS);
            T result;
            long started = System.nanoTime();
            long elapsed;
            try {
                result = operation.get();
                elapsed = System.nanoTime() - started;
            } catch (RuntimeException ex) {
                elapsed = System.nanoTime() - started;
                record(label, elapsed, false, ex);
                allValid = false;
                continue;
            } finally {
                cutoff.cancel(false);
            }
            try {
                validate.accept(result);
                record(label, elapsed, true, null);
                allValid &= elapsed <= TimeUnit.SECONDS.toNanos(LIMIT_SECONDS);
            } catch (AssertionError | RuntimeException ex) {
                record(label, elapsed, false, ex);
                allValid = false;
            }
        }
        return allValid;
    }

    private static void record(String label, long elapsed, boolean correct, Throwable error) {
        System.out.printf(Locale.ROOT, "%s elapsed_ms=%.3f correct=%s timeout=false%n",
                label, elapsed / 1_000_000.0, correct);
        if (error != null) {
            System.out.println(label + " detail=" + error);
        }
    }
}
