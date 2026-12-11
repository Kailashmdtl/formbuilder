package com.formbuilder.web.rest;

import com.formbuilder.domain.Application;
import com.formbuilder.domain.GenerationJob;
import com.formbuilder.repository.ApplicationRepository;
import com.formbuilder.repository.GenerationJobRepository;
import com.formbuilder.security.SecurityUtils;
import com.formbuilder.service.generator.GenerationService;
import com.formbuilder.service.generator.GenerationService.SpecInvalidException;
import com.formbuilder.service.generator.JdlConverter;
import com.formbuilder.service.generator.MssqlSchemaGenerator;
import com.formbuilder.service.generator.spec.AppSpec;
import com.formbuilder.service.generator.spec.AuthConfig;
import com.formbuilder.service.generator.spec.SpecValidator;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.JacksonException;

/** Application JSON, JDL, SQL Server schema, generation jobs and ZIP downloads. All owner-scoped. */
@RestController
@RequestMapping("/api")
public class GeneratorResource {

    private final ApplicationRepository applicationRepository;
    private final GenerationJobRepository jobRepository;
    private final GenerationService generationService;

    public GeneratorResource(
        ApplicationRepository applicationRepository,
        GenerationJobRepository jobRepository,
        GenerationService generationService
    ) {
        this.applicationRepository = applicationRepository;
        this.jobRepository = jobRepository;
        this.generationService = generationService;
    }

    /** The application JSON with its validation result. */
    @GetMapping("/applications/{applicationId}/spec")
    public SpecResponse spec(@PathVariable Long applicationId) {
        AppSpec spec = generationService.buildSpec(owned(applicationId));
        List<String> errors = SpecValidator.validate(spec);
        return new SpecResponse(spec, errors.isEmpty(), errors);
    }

    @GetMapping(value = "/applications/{applicationId}/jdl", produces = MediaType.TEXT_PLAIN_VALUE)
    public String jdl(@PathVariable Long applicationId) {
        return JdlConverter.toJdl(validSpec(applicationId));
    }

    @GetMapping(value = "/applications/{applicationId}/schema-mssql.sql", produces = MediaType.TEXT_PLAIN_VALUE)
    public String schema(@PathVariable Long applicationId) {
        return MssqlSchemaGenerator.toSql(validSpec(applicationId));
    }

    /** "Authentication and user management" settings of the generated application: current values, defaults and allowed choices. */
    @GetMapping("/applications/{applicationId}/auth-config")
    public AuthConfigResponse authConfig(@PathVariable Long applicationId) {
        Application app = owned(applicationId);
        return new AuthConfigResponse(AuthConfig.merge(generationService.authConfig(app)), AuthConfig.DEFAULTS, AuthConfig.CHOICES);
    }

    @PutMapping("/applications/{applicationId}/auth-config")
    public ResponseEntity<?> saveAuthConfig(@PathVariable Long applicationId, @RequestBody java.util.Map<String, String> values) {
        Application app = owned(applicationId);
        java.util.Map<String, String> errors = AuthConfig.validate(values);
        if (!errors.isEmpty()) {
            List<String> list = errors
                .entrySet()
                .stream()
                .map(e -> e.getKey() + ": " + e.getValue())
                .toList();
            return ResponseEntity.badRequest().body(new InvalidResponse("Some settings are invalid.", list));
        }
        java.util.Map<String, String> merged = AuthConfig.merge(values);
        app.setAuthConfigJson(generationService.toJson(merged));
        applicationRepository.save(app);
        return ResponseEntity.ok(new AuthConfigResponse(merged, AuthConfig.DEFAULTS, AuthConfig.CHOICES));
    }

    /** Validates any application JSON (e.g. one edited by hand) and returns its JDL when valid. */
    @PostMapping(value = "/generator/validate", consumes = MediaType.APPLICATION_JSON_VALUE)
    public ValidationResponse validate(@RequestBody String json) {
        AppSpec spec;
        try {
            spec = generationService.parseSpec(json);
        } catch (JacksonException e) {
            return new ValidationResponse(false, List.of("The JSON could not be read: " + e.getOriginalMessage()), null);
        }
        List<String> errors = SpecValidator.validate(spec);
        return new ValidationResponse(errors.isEmpty(), errors, errors.isEmpty() ? JdlConverter.toJdl(spec) : null);
    }

    @PostMapping("/applications/{applicationId}/generations")
    public ResponseEntity<JobResponse> start(@PathVariable Long applicationId, @RequestBody(required = false) StartRequest request) {
        GenerationJob job = generationService.start(
            owned(applicationId),
            login(),
            request != null && Boolean.TRUE.equals(request.verifyBuild())
        );
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(toResponse(job, false));
    }

    @GetMapping("/applications/{applicationId}/generations")
    public List<JobResponse> list(@PathVariable Long applicationId) {
        owned(applicationId);
        return jobRepository
            .findTop20ByApplication_IdAndOwnerLoginOrderByCreatedAtDesc(applicationId, login())
            .stream()
            .map(j -> toResponse(j, false))
            .toList();
    }

    @GetMapping("/generations/{jobKey}")
    public JobResponse get(@PathVariable String jobKey) {
        return toResponse(job(jobKey), true);
    }

    @GetMapping("/generations/{jobKey}/download")
    public ResponseEntity<Resource> download(@PathVariable String jobKey) {
        GenerationJob job = job(jobKey);
        Path zip = job.getStatus() == GenerationJob.Status.SUCCEEDED ? generationService.zipPath(job) : null;
        if (zip == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "No ZIP is available for this generation.");
        return ResponseEntity.ok()
            .contentType(MediaType.parseMediaType("application/zip"))
            .header(
                HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment().filename(zip.getFileName().toString()).build().toString()
            )
            .body(new FileSystemResource(zip));
    }

    @DeleteMapping("/generations/{jobKey}")
    public ResponseEntity<Void> delete(@PathVariable String jobKey) {
        generationService.delete(job(jobKey));
        return ResponseEntity.noContent().build();
    }

    @ExceptionHandler(SpecInvalidException.class)
    public ResponseEntity<InvalidResponse> invalid(SpecInvalidException e) {
        return ResponseEntity.badRequest().body(
            new InvalidResponse("The application JSON is not valid. Fix the listed problems in the form builder.", e.getErrors())
        );
    }

    private AppSpec validSpec(Long applicationId) {
        AppSpec spec = generationService.buildSpec(owned(applicationId));
        List<String> errors = SpecValidator.validate(spec);
        if (!errors.isEmpty()) throw new SpecInvalidException(errors);
        return spec;
    }

    private GenerationJob job(String jobKey) {
        return generationService
            .findOwned(jobKey, login())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Generation not found"));
    }

    private Application owned(Long applicationId) {
        return applicationRepository
            .findByIdAndOwnerLogin(applicationId, login())
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Application not found"));
    }

    private String login() {
        return SecurityUtils.getCurrentUserLogin().orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }

    private JobResponse toResponse(GenerationJob j, boolean withDetails) {
        return new JobResponse(
            j.getJobKey(),
            j.getStatus().name(),
            j.getCurrentStep(),
            Boolean.TRUE.equals(j.getVerifyBuild()),
            j.getErrorMessage(),
            j.getZipSize(),
            j.getCreatedAt(),
            j.getStartedAt(),
            j.getFinishedAt(),
            withDetails ? j.getLog() : null,
            withDetails ? j.getJdl() : null,
            withDetails ? j.getSpecJson() : null
        );
    }

    public record StartRequest(Boolean verifyBuild) {}

    public record AuthConfigResponse(
        java.util.Map<String, String> values,
        java.util.Map<String, String> defaults,
        java.util.Map<String, List<String>> choices
    ) {}

    public record SpecResponse(AppSpec spec, boolean valid, List<String> errors) {}

    public record ValidationResponse(boolean valid, List<String> errors, String jdl) {}

    public record InvalidResponse(String message, List<String> errors) {}

    public record JobResponse(
        String id,
        String status,
        String step,
        boolean verifyBuild,
        String error,
        Long zipSize,
        Instant createdAt,
        Instant startedAt,
        Instant finishedAt,
        String log,
        String jdl,
        String specJson
    ) {}
}
