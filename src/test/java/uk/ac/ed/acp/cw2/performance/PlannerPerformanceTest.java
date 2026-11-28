package uk.ac.ed.acp.cw2.performance;

import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class PlannerPerformanceTest {
    @TempDir
    private Path temporaryDirectory;

    @ParameterizedTest(name = "M01 {0}")
    @ValueSource(strings = {
            "geometry-small", "planner-1", "planner-20", "planner-100", "planner-obstacles", "planner-unreachable"
    })
    void m01MeasureEachOperationWithAHardCutoff(String workload) throws Exception {
        String java = System.getProperty("os.name").startsWith("Windows") ? "java.exe" : "java";
        Path executable = Path.of(System.getProperty("java.home"), "bin", java);
        String classpath = System.getProperty("surefire.test.class.path", System.getProperty("java.class.path"));
        Path log = temporaryDirectory.resolve(workload + ".log");
        Process process = new ProcessBuilder(executable.toString(), "-cp", classpath,
                PlannerTimingWorker.class.getName(), workload)
                .redirectErrorStream(true)
                .redirectOutput(log.toFile())
                .start();

        boolean finished;
        try {
            int samples = workload.equals("planner-unreachable") ? 1 : PlannerTimingWorker.SAMPLES;
            finished = process.waitFor(PlannerTimingWorker.LIMIT_SECONDS * samples + 20, TimeUnit.SECONDS);
        } finally {
            if (process.isAlive()) {
                process.destroyForcibly().waitFor();
            }
        }
        String output = Files.readString(log);
        System.out.print(output);
        assertTrue(finished, () -> workload + " worker timed out and was stopped\n" + output);
        assertNotEquals(124, process.exitValue(), () -> workload + " exceeded the operation limit\n" + output);
        assertEquals(0, process.exitValue(), () -> workload + " failed validation or timing\n" + output);
    }
}
