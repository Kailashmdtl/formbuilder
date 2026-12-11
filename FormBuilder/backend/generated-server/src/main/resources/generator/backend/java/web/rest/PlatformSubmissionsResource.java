package __PKG__.web.rest;

import __PKG__.domain.AppForm;
import __PKG__.repository.AppFormRepository;
import __PKG__.service.formplatform.AccessService;
import __PKG__.service.formplatform.AuditService;
import __PKG__.service.formplatform.FormRegistry;
import __PKG__.service.formplatform.SubmissionService;
import __PKG__.service.formplatform.SubmissionService.Option;
import __PKG__.service.formplatform.SubmissionService.Summary;
import __PKG__.service.formplatform.SubmissionService.View;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;

/** Forms and their submissions, for all three roles; every call is authorised in the services. */
@RestController
@RequestMapping("/api")
public class PlatformSubmissionsResource {

    public record FormView(String formKey, String name, String description, boolean enabled) {}

    public record FormUpdate(Boolean enabled) {}

    public record Review(String status, String comment) {}

    private final SubmissionService submissions;
    private final AccessService access;
    private final AppFormRepository forms;
    private final AuditService audit;

    public PlatformSubmissionsResource(SubmissionService submissions, AccessService access, AppFormRepository forms, AuditService audit) {
        this.submissions = submissions;
        this.access = access;
        this.forms = forms;
        this.audit = audit;
    }

    /** Users: enabled forms they can fill in. Administrators: forms they may view. Super Admin: all forms. */
    @GetMapping("/forms")
    @Transactional(readOnly = true)
    public List<FormView> forms() {
        var a = access.current();
        Set<String> keys = a.plainUser() ? access.enabledForms() : access.adminForms(a);
        return forms
            .findAllByOrderBySortOrderAsc()
            .stream()
            .filter(f -> keys.contains(f.formKey))
            .map(f -> new FormView(f.formKey, f.name, f.description, f.enabled))
            .toList();
    }

    @PutMapping("/forms/{formKey}")
    @Transactional
    public FormView updateForm(@PathVariable String formKey, @RequestBody FormUpdate body) {
        var a = access.requireSuperAdmin();
        AppForm f = access.form(formKey);
        if (body.enabled() != null) f.enabled = body.enabled();
        forms.save(f);
        audit.log(a.login(), f.enabled ? "FORM_ENABLED" : "FORM_DISABLED", "Form", formKey, null);
        return new FormView(f.formKey, f.name, f.description, f.enabled);
    }

    @GetMapping("/forms/{formKey}/options")
    public List<Option> options(@PathVariable String formKey) {
        return submissions.options(formKey);
    }

    @PostMapping("/forms/{formKey}/submissions")
    public ResponseEntity<View> submit(@PathVariable String formKey, @RequestBody JsonNode data) {
        return ResponseEntity.status(HttpStatus.CREATED).body(submissions.create(formKey, data));
    }

    @GetMapping("/forms/{formKey}/submissions")
    public ResponseEntity<List<Summary>> formSubmissions(
        @PathVariable String formKey,
        @RequestParam(required = false) String status,
        @RequestParam(required = false) String q,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size,
        @RequestParam(required = false) String sort
    ) {
        FormRegistry.get(formKey);
        return page(submissions.search(formKey, status, q, null, page, size, sort));
    }

    /** All submissions the caller may see; filter by form, status, owner, or text (owner name, e-mail, id). */
    @GetMapping("/submissions")
    public ResponseEntity<List<Summary>> search(
        @RequestParam(required = false) String formKey,
        @RequestParam(required = false) String status,
        @RequestParam(required = false) String q,
        @RequestParam(required = false) Long ownerId,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size,
        @RequestParam(required = false) String sort
    ) {
        return page(submissions.search(formKey, status, q, ownerId, page, size, sort));
    }

    @GetMapping("/submissions/export")
    public ResponseEntity<byte[]> export(@RequestParam String formKey) {
        String csv = "﻿" + submissions.exportCsv(formKey); // BOM so Excel opens UTF-8 correctly
        return ResponseEntity.ok()
            .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
            .header(
                HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment()
                    .filename(formKey + "-submissions.csv")
                    .build()
                    .toString()
            )
            .body(csv.getBytes(StandardCharsets.UTF_8));
    }

    @GetMapping("/submissions/{id}")
    public View get(@PathVariable Long id) {
        return submissions.get(id);
    }

    @PutMapping("/submissions/{id}")
    public View update(@PathVariable Long id, @RequestBody JsonNode body) {
        JsonNode data = body.has("data") ? body.get("data") : body;
        return submissions.update(id, data);
    }

    @PostMapping("/submissions/{id}/review")
    public View review(@PathVariable Long id, @RequestBody Review body) {
        if (body.status() == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "status is required");
        return submissions.review(id, body.status().toUpperCase(), body.comment());
    }

    @DeleteMapping("/submissions/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        submissions.delete(id);
        return ResponseEntity.noContent().build();
    }

    private static <T> ResponseEntity<List<T>> page(Page<T> p) {
        return ResponseEntity.ok().header("X-Total-Count", String.valueOf(p.getTotalElements())).body(p.getContent());
    }
}
