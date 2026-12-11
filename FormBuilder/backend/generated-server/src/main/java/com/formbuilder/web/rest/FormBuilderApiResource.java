package com.formbuilder.web.rest;

import com.formbuilder.domain.Application;
import com.formbuilder.domain.FormDefinition;
import com.formbuilder.domain.FormSubmission;
import com.formbuilder.repository.ApplicationRepository;
import com.formbuilder.repository.FormDefinitionRepository;
import com.formbuilder.repository.FormSubmissionRepository;
import com.formbuilder.security.SecurityUtils;
import com.formbuilder.service.SubmissionValidator;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@RestController
@RequestMapping("/api")
@Transactional(rollbackFor = Exception.class)
public class FormBuilderApiResource {

    private final ApplicationRepository applicationRepository;
    private final FormDefinitionRepository formDefinitionRepository;
    private final ObjectMapper objectMapper;
    private final FormSubmissionRepository submissionRepository;

    @Value("${app.public-base-url:http://localhost:4200}")
    private String publicBaseUrl;

    public FormBuilderApiResource(
        ApplicationRepository applicationRepository,
        FormDefinitionRepository formDefinitionRepository,
        ObjectMapper objectMapper,
        FormSubmissionRepository submissionRepository
    ) {
        this.submissionRepository = submissionRepository;
        this.applicationRepository = applicationRepository;
        this.formDefinitionRepository = formDefinitionRepository;
        this.objectMapper = objectMapper;
    }

    @GetMapping("/applications/{applicationId}/forms")
    public List<FormSummary> getForms(@PathVariable Long applicationId) {
        requireOwnedApplication(applicationId);
        return formDefinitionRepository.findAllByApplication_IdOrderByCreatedAtDesc(applicationId).stream().map(this::toSummary).toList();
    }

    @PostMapping("/applications/{applicationId}/forms")
    public FormResponse createForm(@PathVariable Long applicationId, @Valid @RequestBody FormPayload payload) throws JacksonException {
        Application application = requireOwnedApplication(applicationId);
        validatePayload(payload);
        Instant now = Instant.now();
        FormDefinition form = new FormDefinition()
            .name(payload.name())
            .application(application)
            .attributesJson(writeJson(payload.attributes(), objectMapper.createObjectNode()))
            .fieldsJson(writeJson(payload.fields(), objectMapper.createArrayNode()))
            // public_id is UNIQUE and SQL Server allows only one NULL in a unique column, so every form gets one now;
            // the form is only reachable publicly while "published" is true.
            .publicId(UUID.randomUUID().toString())
            .published(false)
            .createdAt(now)
            .updatedAt(now);
        return toResponse(formDefinitionRepository.save(form));
    }

    @GetMapping("/forms/{formId}")
    public FormResponse getForm(@PathVariable Long formId) throws JacksonException {
        return toResponse(requireOwnedForm(formId));
    }

    @PutMapping("/forms/{formId}")
    public FormResponse updateForm(@PathVariable Long formId, @Valid @RequestBody FormPayload payload) throws JacksonException {
        validatePayload(payload);
        FormDefinition form = requireOwnedForm(formId);
        form.setName(payload.name());
        form.setAttributesJson(writeJson(payload.attributes(), objectMapper.createObjectNode()));
        form.setFieldsJson(writeJson(payload.fields(), objectMapper.createArrayNode()));
        form.setUpdatedAt(Instant.now());
        return toResponse(formDefinitionRepository.save(form));
    }

    @DeleteMapping("/forms/{formId}")
    public ResponseEntity<Void> deleteForm(@PathVariable Long formId) {
        FormDefinition form = requireOwnedForm(formId);
        submissionRepository.deleteAllByFormId(form.getId());
        formDefinitionRepository.delete(form);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/forms/{formId}/publish")
    public PublishResponse publishForm(@PathVariable Long formId) throws JacksonException {
        FormDefinition form = requireOwnedForm(formId);
        if (form.getPublicId() == null || form.getPublicId().isBlank()) {
            form.setPublicId(UUID.randomUUID().toString());
        }
        form.setPublished(true);
        form.setPublishedAt(Instant.now());
        form.setUpdatedAt(form.getPublishedAt());
        formDefinitionRepository.save(form);
        String publicUrl = publicBaseUrl.replaceAll("/+$", "") + "/embed/" + form.getPublicId();
        String embedCode =
            "<iframe src=\"" + publicUrl + "\" width=\"100%\" height=\"700\" style=\"border:0;\" title=\"Published form\"></iframe>";
        return new PublishResponse(form.getPublicId(), publicUrl, embedCode, true, form.getPublishedAt());
    }

    @PostMapping("/forms/{formId}/unpublish")
    public ResponseEntity<Void> unpublishForm(@PathVariable Long formId) {
        FormDefinition form = requireOwnedForm(formId);
        form.setPublished(false);
        form.setPublishedAt(null);
        form.setUpdatedAt(Instant.now());
        formDefinitionRepository.save(form);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/public/forms/{publicId}")
    public FormResponse getPublicForm(@PathVariable String publicId) throws JacksonException {
        FormDefinition form = formDefinitionRepository
            .findByPublicIdAndPublishedTrue(publicId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Published form not found"));
        return toResponse(form);
    }

    /** Public: stores a submission of a published form after validating it against the form's rules. */
    @PostMapping("/public/forms/{publicId}/submissions")
    public ResponseEntity<?> submitPublicForm(@PathVariable String publicId, @RequestBody JsonNode data) throws JacksonException {
        FormDefinition form = formDefinitionRepository
            .findByPublicIdAndPublishedTrue(publicId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Published form not found"));
        JsonNode fields = form.getFieldsJson() == null ? objectMapper.createArrayNode() : objectMapper.readTree(form.getFieldsJson());
        SubmissionValidator.Result result = SubmissionValidator.validate(fields, data);
        if (!result.valid()) {
            return ResponseEntity.badRequest().body(
                Map.of("message", "Please fix the highlighted fields.", "fieldErrors", result.errors())
            );
        }
        String json = objectMapper.writeValueAsString(result.values());
        if (json.length() > 200_000) throw new ResponseStatusException(HttpStatus.CONTENT_TOO_LARGE, "Submission is too large");
        FormSubmission submission = new FormSubmission();
        submission.setForm(form);
        submission.setDataJson(json);
        submission.setSubmittedAt(Instant.now());
        submission = submissionRepository.save(submission);
        return ResponseEntity.status(HttpStatus.CREATED).body(
            new SubmissionResponse(submission.getId(), result.values(), submission.getSubmittedAt())
        );
    }

    @GetMapping("/forms/{formId}/submissions")
    public SubmissionPage getSubmissions(
        @PathVariable Long formId,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) throws JacksonException {
        FormDefinition form = requireOwnedForm(formId);
        Page<FormSubmission> result = submissionRepository.findAllByForm_IdOrderBySubmittedAtDesc(
            form.getId(),
            PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 100))
        );
        List<SubmissionResponse> items = new java.util.ArrayList<>();
        for (FormSubmission s : result.getContent())
            items.add(new SubmissionResponse(s.getId(), objectMapper.readTree(s.getDataJson()), s.getSubmittedAt()));
        return new SubmissionPage(items, result.getTotalElements(), result.getNumber(), result.getSize());
    }

    private Application requireOwnedApplication(Long applicationId) {
        String login = currentLogin();
        return applicationRepository
            .findByIdAndOwnerLogin(applicationId, login)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Application not found"));
    }

    private FormDefinition requireOwnedForm(Long formId) {
        String login = currentLogin();
        return formDefinitionRepository
            .findByIdAndApplication_Owner_Login(formId, login)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Form not found"));
    }

    private String currentLogin() {
        return SecurityUtils.getCurrentUserLogin().orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }

    private FormSummary toSummary(FormDefinition form) {
        return new FormSummary(
            form.getId(),
            form.getApplication().getId(),
            form.getName(),
            readFieldCount(form.getFieldsJson()),
            form.getCreatedAt(),
            form.getUpdatedAt()
        );
    }

    private int readFieldCount(String fieldsJson) {
        if (fieldsJson == null) {
            return 0;
        }
        try {
            JsonNode fields = objectMapper.readTree(fieldsJson);
            return fields.isArray() ? fields.size() : 0;
        } catch (JacksonException e) {
            throw new IllegalStateException("Stored form fields contain invalid JSON", e);
        }
    }

    private FormResponse toResponse(FormDefinition form) throws JacksonException {
        JsonNode attributes =
            form.getAttributesJson() == null ? objectMapper.createObjectNode() : objectMapper.readTree(form.getAttributesJson());
        JsonNode fields = form.getFieldsJson() == null ? objectMapper.createArrayNode() : objectMapper.readTree(form.getFieldsJson());
        return new FormResponse(
            form.getId(),
            form.getApplication().getId(),
            form.getApplication().getName(),
            form.getName(),
            attributes,
            fields,
            form.getCreatedAt(),
            form.getUpdatedAt(),
            form.getPublicId(),
            form.getPublished(),
            form.getPublishedAt()
        );
    }

    private void validatePayload(FormPayload payload) {
        if (payload.attributes() != null && !payload.attributes().isNull() && !payload.attributes().isObject()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "attributes must be an object");
        }
        if (payload.fields() != null && !payload.fields().isNull() && !payload.fields().isArray()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "fields must be an array");
        }
    }

    private String writeJson(JsonNode value, JsonNode defaultValue) throws JacksonException {
        return objectMapper.writeValueAsString(value == null || value.isNull() ? defaultValue : value);
    }

    public record FormPayload(@NotBlank @Size(max = 150) String name, JsonNode attributes, JsonNode fields) {}

    public record FormSummary(Long id, Long applicationId, String name, int fieldCount, Instant createdAt, Instant updatedAt) {}

    public record FormResponse(
        Long id,
        Long applicationId,
        String applicationName,
        String name,
        JsonNode attributes,
        JsonNode fields,
        Instant createdAt,
        Instant updatedAt,
        String publicId,
        Boolean published,
        Instant publishedAt
    ) {}

    public record SubmissionResponse(Long id, Object data, Instant submittedAt) {}

    public record SubmissionPage(List<SubmissionResponse> items, long total, int page, int size) {}

    public record PublishResponse(String publicId, String publicUrl, String embedCode, boolean published, Instant publishedAt) {}
}
