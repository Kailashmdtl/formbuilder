package com.formbuilder.service.generator;

import com.formbuilder.domain.Application;
import com.formbuilder.domain.FormDefinition;
import com.formbuilder.domain.GenerationJob;
import com.formbuilder.domain.GenerationJob.Status;
import com.formbuilder.repository.FormDefinitionRepository;
import com.formbuilder.repository.GenerationJobRepository;
import com.formbuilder.service.generator.spec.AppSpec;
import com.formbuilder.service.generator.spec.AppSpec.FormSpec;
import com.formbuilder.service.generator.spec.SpecBuilder;
import com.formbuilder.service.generator.spec.SpecBuilder.SourceForm;
import com.formbuilder.service.generator.spec.SpecValidator;
import jakarta.annotation.PreDestroy;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.SerializationFeature;

/**
 * Orchestrates full-stack generation: application JSON → validation → JDL → JHipster backend → custom Angular
 * frontend → SQL Server script → optional build verification → ZIP. Each job runs in its own workspace
 * directory {@code <root>/<owner-hash>/<job-key>/} on a bounded thread pool.
 */
@Service
public class GenerationService {

    private static final Logger LOG = LoggerFactory.getLogger(GenerationService.class);
    private static final List<Status> ACTIVE = List.of(Status.QUEUED, Status.RUNNING);
    private static final int MAX_LOG_CHARS = 400_000;

    private final GenerationJobRepository jobRepository;
    private final FormDefinitionRepository formRepository;
    private final ObjectMapper objectMapper;
    private final ExecutorService executor;
    private final Path workspaceRoot;
    private final String jhipsterCommand;
    private final Duration timeout;
    private final int maxActivePerUser;
    private final boolean mavenOffline;

    public GenerationService(
        GenerationJobRepository jobRepository,
        FormDefinitionRepository formRepository,
        ObjectMapper objectMapper,
        @Value("${formbuilder.generator.workspace-root:${user.home}/.formbuilder/workspaces}") String workspaceRoot,
        @Value("${formbuilder.generator.jhipster-command:}") String jhipsterCommand,
        @Value("${formbuilder.generator.timeout-minutes:20}") long timeoutMinutes,
        @Value("${formbuilder.generator.max-concurrent-jobs:2}") int maxConcurrent,
        @Value("${formbuilder.generator.max-active-jobs-per-user:1}") int maxActivePerUser,
        @Value("${formbuilder.generator.maven-offline:false}") boolean mavenOffline
    ) {
        this.jobRepository = jobRepository;
        this.formRepository = formRepository;
        this.objectMapper = objectMapper.rebuild().enable(SerializationFeature.INDENT_OUTPUT).build();
        this.workspaceRoot = Paths.get(workspaceRoot).toAbsolutePath().normalize();
        this.jhipsterCommand = jhipsterCommand == null || jhipsterCommand.isBlank() ? ProcessRunner.tool("jhipster") : jhipsterCommand;
        this.timeout = Duration.ofMinutes(timeoutMinutes);
        this.maxActivePerUser = maxActivePerUser;
        this.mavenOffline = mavenOffline;
        this.executor = Executors.newFixedThreadPool(
            Math.max(1, maxConcurrent),
            Thread.ofPlatform().name("generator-", 0).daemon().factory()
        );
    }

    @PreDestroy
    void shutdown() {
        executor.shutdownNow();
    }

    /** Jobs that were running when the server stopped can never finish. */
    @EventListener(ApplicationReadyEvent.class)
    public void failInterruptedJobs() {
        for (GenerationJob job : jobRepository.findAllByStatusIn(ACTIVE)) {
            job.setStatus(Status.FAILED);
            job.setErrorMessage("The server was restarted while this job was running. Start a new generation.");
            job.setFinishedAt(Instant.now());
            jobRepository.save(job);
        }
    }

    // ------------------------------------------------------------------ spec

    public AppSpec buildSpec(Application app) {
        List<FormDefinition> forms = new ArrayList<>(formRepository.findAllByApplication_IdOrderByCreatedAtDesc(app.getId()));
        forms.sort(
            Comparator.comparing(FormDefinition::getCreatedAt, Comparator.nullsLast(Comparator.naturalOrder())).thenComparing(
                FormDefinition::getId
            )
        );
        List<SourceForm> sources = forms
            .stream()
            .map(f -> new SourceForm(f.getId(), f.getName(), readTree(f.getAttributesJson()), readTree(f.getFieldsJson())))
            .toList();
        AppSpec spec = SpecBuilder.build(app.getId(), app.getName(), app.getDescription(), sources);
        return new AppSpec(spec.specVersion(), spec.application(), spec.forms(), authConfig(app));
    }

    /** The stored authentication settings of an application (unknown keys dropped); empty when none were saved. */
    public java.util.Map<String, String> authConfig(Application app) {
        java.util.Map<String, String> out = new java.util.LinkedHashMap<>();
        String json = app.getAuthConfigJson();
        if (json == null || json.isBlank()) return out;
        objectMapper
            .readTree(json)
            .properties()
            .forEach(e -> out.put(e.getKey(), e.getValue().isNull() ? null : e.getValue().asString()));
        return out;
    }

    public String toJson(Object value) {
        return objectMapper.writeValueAsString(value);
    }

    public AppSpec parseSpec(String json) {
        return objectMapper.readValue(json, AppSpec.class);
    }

    private tools.jackson.databind.JsonNode readTree(String json) {
        return json == null || json.isBlank() ? null : objectMapper.readTree(json);
    }

    // ------------------------------------------------------------------ jobs

    public GenerationJob start(Application app, String login, boolean verifyBuild) {
        AppSpec spec = buildSpec(app);
        List<String> errors = SpecValidator.validate(spec);
        if (!errors.isEmpty()) throw new SpecInvalidException(errors);
        if (jobRepository.countByOwnerLoginAndStatusIn(login, ACTIVE) >= maxActivePerUser) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "A generation is already running. Wait for it to finish.");
        }
        GenerationJob job = new GenerationJob();
        job.setJobKey(UUID.randomUUID().toString());
        job.setApplication(app);
        job.setOwnerLogin(login);
        job.setStatus(Status.QUEUED);
        job.setCurrentStep("Queued");
        job.setVerifyBuild(verifyBuild);
        job.setSpecJson(toJson(spec));
        job.setJdl(JdlConverter.toJdl(spec));
        job.setLog("");
        job.setCreatedAt(Instant.now());
        GenerationJob saved = jobRepository.save(job);
        executor.submit(() -> execute(saved.getId(), spec, login, verifyBuild));
        return saved;
    }

    public Optional<GenerationJob> findOwned(String jobKey, String login) {
        return jobRepository.findByJobKeyAndOwnerLogin(jobKey, login);
    }

    public Path zipPath(GenerationJob job) {
        if (job.getZipPath() == null) return null;
        Path p = Paths.get(job.getZipPath()).toAbsolutePath().normalize();
        return p.startsWith(workspaceRoot) && Files.isRegularFile(p) ? p : null;
    }

    public void delete(GenerationJob job) {
        if (ACTIVE.contains(job.getStatus())) throw new ResponseStatusException(HttpStatus.CONFLICT, "The job is still running.");
        deleteWorkspace(job);
        jobRepository.delete(job);
    }

    public void deleteAllForApplication(Long applicationId) {
        for (GenerationJob job : jobRepository.findAllByApplication_Id(applicationId)) deleteWorkspace(job);
        jobRepository.deleteAllByApplicationId(applicationId);
    }

    private void deleteWorkspace(GenerationJob job) {
        Path dir = workspaceFor(job.getOwnerLogin(), job.getJobKey());
        if (!Files.exists(dir)) return;
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            });
        } catch (IOException | UncheckedIOException e) {
            LOG.warn("Could not delete workspace {}: {}", dir, e.getMessage());
        }
    }

    Path workspaceFor(String login, String jobKey) {
        if (!jobKey.matches("[0-9a-f-]{36}")) throw new IllegalArgumentException("Invalid job key");
        Path dir = workspaceRoot.resolve(ownerHash(login)).resolve(jobKey).normalize();
        if (!dir.startsWith(workspaceRoot)) throw new IllegalArgumentException("Invalid workspace");
        return dir;
    }

    static String ownerHash(String login) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(login.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(d, 0, 12);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    // ------------------------------------------------------------------ execution

    private final class JobLog implements Consumer<String> {

        private final Long jobId;
        private final StringBuilder buffer = new StringBuilder();
        private long lastFlush = 0;

        JobLog(Long jobId) {
            this.jobId = jobId;
        }

        @Override
        public synchronized void accept(String line) {
            LOG.debug("[job {}] {}", jobId, line);
            if (buffer.length() < MAX_LOG_CHARS) buffer.append(line).append('\n');
            else if (buffer.length() < MAX_LOG_CHARS + 100) buffer.append("… log truncated …\n");
            if (System.currentTimeMillis() - lastFlush > 1500) flush();
        }

        synchronized void flush() {
            lastFlush = System.currentTimeMillis();
            String text = buffer.toString();
            update(jobId, j -> j.setLog(text));
        }
    }

    private void update(Long jobId, Consumer<GenerationJob> change) {
        jobRepository.findById(jobId).ifPresent(j -> {
            change.accept(j);
            jobRepository.save(j);
        });
    }

    private void step(Long jobId, JobLog log, String name) {
        log.accept("");
        log.accept("==> " + name);
        log.flush();
        update(jobId, j -> j.setCurrentStep(name));
    }

    void execute(Long jobId, AppSpec initialSpec, String login, boolean verifyBuild) {
        JobLog log = new JobLog(jobId);
        update(jobId, j -> {
            j.setStatus(Status.RUNNING);
            j.setStartedAt(Instant.now());
        });
        try {
            GenerationJob job = jobRepository.findById(jobId).orElseThrow();
            Path workspace = workspaceFor(login, job.getJobKey());
            AppSpec spec = initialSpec;
            String baseName = spec.application().baseName();
            Path project = workspace.resolve(baseName);
            Path backend = project.resolve("backend");
            Path frontend = project.resolve("frontend");
            Files.createDirectories(backend);

            step(jobId, log, "1/6 Writing application JSON, JDL and SQL Server schema");
            String jdl = JdlConverter.toJdl(spec);
            Files.writeString(project.resolve("app.jdl"), jdl);
            Files.createDirectories(project.resolve("database"));
            Files.writeString(project.resolve("database/schema-mssql.sql"), MssqlSchemaGenerator.toSql(spec));
            log.accept("Wrote app.jdl and database/schema-mssql.sql for " + spec.forms().size() + " form(s).");

            step(jobId, log, "2/6 Generating Spring Boot backend with JHipster");
            // A local .yo-rc.json stops Yeoman from walking up into a parent project.
            Files.writeString(backend.resolve(".yo-rc.json"), "{\n  \"generator-jhipster\": {}\n}\n");
            Files.writeString(backend.resolve("app.jdl"), jdl);
            int code = ProcessRunner.run(
                List.of(jhipsterCommand, "jdl", "app.jdl", "--skip-install", "--skip-git", "--force", "--no-insight"),
                backend,
                timeout,
                log
            );
            if (code != 0 || !Files.exists(backend.resolve("pom.xml"))) throw new IllegalStateException(
                "JHipster exited with code " + code + ". See the log for details."
            );

            step(jobId, log, "3/6 Configuring backend (database profiles, CORS, REST paths, users, roles and submissions)");
            BackendPostProcessor.apply(backend, log);
            spec = withActualApiPaths(spec, backend, log);
            BackendModuleGenerator.apply(spec, backend, log);
            Files.writeString(project.resolve("application.json"), toJson(spec));
            final String finalSpec = toJson(spec);
            update(jobId, j -> {
                j.setSpecJson(finalSpec);
                j.setJdl(jdl);
            });

            step(jobId, log, "4/6 Generating Angular frontend");
            List<String> written = AngularClientGenerator.generate(spec, frontend);
            log.accept("Generated " + written.size() + " frontend files.");
            Files.writeString(project.resolve("README.md"), ProjectReadme.render(spec));

            if (verifyBuild) {
                step(jobId, log, "5/6 Verifying builds (Maven compile, npm install, ng build)");
                List<String> mvn = new ArrayList<>(List.of(backend.resolve(ProcessRunner.isWindows() ? "mvnw.cmd" : "mvnw").toString()));
                if (mavenOffline) mvn.add("-o");
                mvn.addAll(List.of("-q", "-DskipTests", "compile"));
                if (!ProcessRunner.isWindows()) backend.resolve("mvnw").toFile().setExecutable(true);
                if (ProcessRunner.run(mvn, backend, timeout, log) != 0) throw new IllegalStateException(
                    "The generated backend does not compile. See the log."
                );
                log.accept("Backend compiles.");
                if (
                    ProcessRunner.run(
                        List.of(ProcessRunner.tool("npm"), "install", "--no-audit", "--no-fund", "--prefer-offline"),
                        frontend,
                        timeout,
                        log
                    ) != 0
                ) {
                    throw new IllegalStateException("npm install failed for the generated frontend. See the log.");
                }
                if (ProcessRunner.run(List.of(ProcessRunner.tool("npx"), "ng", "build"), frontend, timeout, log) != 0) {
                    throw new IllegalStateException("The generated frontend does not build. See the log.");
                }
                log.accept("Frontend builds.");
            } else {
                step(jobId, log, "5/6 Build verification skipped");
            }

            step(jobId, log, "6/6 Packaging ZIP");
            Path zip = workspace.resolve(baseName + ".zip");
            long size = ZipPackager.zip(project, zip);
            log.accept("Created " + zip.getFileName() + " (" + size / 1024 + " KB).");
            log.flush();
            update(jobId, j -> {
                j.setStatus(Status.SUCCEEDED);
                j.setCurrentStep("Completed");
                j.setZipPath(zip.toString());
                j.setZipSize(size);
                j.setFinishedAt(Instant.now());
            });
        } catch (Exception e) {
            LOG.warn("Generation job {} failed", jobId, e);
            String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            log.accept("ERROR: " + message);
            log.flush();
            update(jobId, j -> {
                j.setStatus(Status.FAILED);
                j.setErrorMessage(message.length() > 1900 ? message.substring(0, 1900) : message);
                j.setFinishedAt(Instant.now());
            });
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
        }
    }

    private static final Pattern REQUEST_MAPPING = Pattern.compile("@RequestMapping\\(\"(/api/[A-Za-z0-9\\-/]+)\"\\)");

    /** JHipster pluralises entity URLs itself; read the real paths from the generated resources. */
    private AppSpec withActualApiPaths(AppSpec spec, Path backend, Consumer<String> log) throws IOException {
        List<FormSpec> forms = new ArrayList<>();
        Map<String, Path> resources;
        try (Stream<Path> walk = Files.walk(backend.resolve("src/main/java"))) {
            resources = walk
                .filter(p -> p.getFileName().toString().endsWith("Resource.java"))
                .collect(java.util.stream.Collectors.toMap(p -> p.getFileName().toString(), p -> p, (a, b) -> a));
        }
        for (FormSpec f : spec.forms()) {
            Path res = resources.get(f.entityName() + "Resource.java");
            if (res == null) throw new IllegalStateException("JHipster did not generate a REST resource for " + f.entityName());
            Matcher m = REQUEST_MAPPING.matcher(Files.readString(res));
            String path = m.find() ? m.group(1) : f.apiPath();
            log.accept(f.entityName() + " → " + path);
            forms.add(f.withApiPath(path));
        }
        return new AppSpec(spec.specVersion(), spec.application(), forms, spec.auth());
    }

    /** Thrown when the application JSON fails validation. */
    public static class SpecInvalidException extends RuntimeException {

        private final List<String> errors;

        public SpecInvalidException(List<String> errors) {
            super("The application cannot be generated: " + String.join(" ", errors));
            this.errors = errors;
        }

        public List<String> getErrors() {
            return errors;
        }
    }
}
