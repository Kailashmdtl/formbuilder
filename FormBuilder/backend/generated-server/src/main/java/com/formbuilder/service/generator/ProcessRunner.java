package com.formbuilder.service.generator;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Runs an external tool (JHipster, Maven, npm) with a fixed argument list: no shell, so no user input is ever
 * interpreted by a shell. Output is streamed to the job log; the whole process tree is killed on timeout.
 */
public final class ProcessRunner {

    private ProcessRunner() {}

    private static final boolean WINDOWS = System.getProperty("os.name", "").toLowerCase().contains("win");

    public static boolean isWindows() {
        return WINDOWS;
    }

    /** "npm" → "npm.cmd" on Windows. */
    public static String tool(String name) {
        return WINDOWS && !name.contains(".") ? name + ".cmd" : name;
    }

    public static int run(List<String> command, Path workingDir, Duration timeout, Consumer<String> log)
        throws IOException, InterruptedException {
        log.accept("$ " + String.join(" ", command));
        ProcessBuilder pb = new ProcessBuilder(command).directory(workingDir.toFile()).redirectErrorStream(true);
        pb.environment().put("CI", "true");
        pb.environment().put("NO_COLOR", "1");
        pb.environment().put("FORCE_COLOR", "0");
        pb.environment().put("NG_CLI_ANALYTICS", "false");
        pb.environment().put("JHI_INSIGHT", "false");
        pb.redirectInput(ProcessBuilder.Redirect.from(nullDevice()));
        Process process = pb.start();
        Thread reader = Thread.ofVirtual().start(() -> {
            try (BufferedReader br = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = br.readLine()) != null) {
                    String clean = line.replaceAll("\u001B\\[[;\\d]*[ -/]*[@-~]", "").stripTrailing();
                    if (!clean.isBlank()) log.accept(clean);
                }
            } catch (IOException ignored) {
                // process ended
            }
        });
        boolean finished = process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS);
        if (!finished) {
            process.descendants().forEach(ProcessHandle::destroyForcibly);
            process.destroyForcibly();
            reader.join(2000);
            throw new IOException("Command timed out after " + timeout.toMinutes() + " minutes: " + command.getFirst());
        }
        reader.join(5000);
        return process.exitValue();
    }

    private static java.io.File nullDevice() {
        return new java.io.File(WINDOWS ? "NUL" : "/dev/null");
    }
}
