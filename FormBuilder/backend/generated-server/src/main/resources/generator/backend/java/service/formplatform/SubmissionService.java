package __PKG__.service.formplatform;

import __PKG__.domain.AppFormSubmission;
import __PKG__.domain.SubmissionHistory;
import __PKG__.domain.User;
import __PKG__.repository.AppFormSubmissionRepository;
import __PKG__.repository.SubmissionHistoryRepository;
import __PKG__.service.formplatform.AccessService.Actor;
import __PKG__.service.formplatform.AccessService.Perm;
import __PKG__.service.formplatform.FormRegistry.Field;
import __PKG__.service.formplatform.FormRegistry.Form;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceException;
import jakarta.persistence.criteria.Predicate;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.node.ObjectNode;

/**
 * Form submissions. The values are stored in the form's own table (generated JPA entity, with its database
 * constraints and Bean Validation rules); {@code form_submission} links each record to its owner and status.
 */
@Service
@Transactional
public class SubmissionService {

    public record Owner(Long id, String email, String firstName, String lastName) {}

    public record FieldInfo(String name, String label, String type, String refForm) {}

    public record Permissions(boolean canEdit, boolean canApprove, boolean canDelete) {}

    public record HistoryItem(String actor, String action, String status, String comment, Instant at) {}

    public record View(
        Long id,
        String formKey,
        String formName,
        Long recordId,
        String status,
        String reviewComment,
        String reviewedBy,
        Instant reviewedAt,
        Instant createdAt,
        Instant updatedAt,
        Owner owner,
        JsonNode data,
        List<FieldInfo> fields,
        Permissions permissions,
        List<HistoryItem> history
    ) {}

    public record Summary(
        Long id,
        String formKey,
        String formName,
        String status,
        Owner owner,
        Instant createdAt,
        Instant updatedAt,
        Map<String, Object> preview
    ) {}

    public record Option(Long id, String label) {}

    private static final Set<String> SORTABLE = Set.of("id", "createdAt", "updatedAt", "status", "formKey");

    private final AppFormSubmissionRepository submissions;
    private final SubmissionHistoryRepository history;
    private final AccessService access;
    private final SettingsService settings;
    private final AuditService audit;
    private final EntityManager em;
    private final Validator validator;
    private final ObjectMapper mapper;

    public SubmissionService(
        AppFormSubmissionRepository submissions,
        SubmissionHistoryRepository history,
        AccessService access,
        SettingsService settings,
        AuditService audit,
        EntityManager em,
        Validator validator,
        ObjectMapper mapper
    ) {
        this.submissions = submissions;
        this.history = history;
        this.access = access;
        this.settings = settings;
        this.audit = audit;
        this.em = em;
        this.validator = validator;
        this.mapper = mapper;
    }

    // ------------------------------------------------------------------ create / read / update / delete

    public View create(String formKey, JsonNode data) {
        Actor a = access.current();
        Form form = FormRegistry.get(formKey);
        if (a.plainUser() && !access.formEnabled(formKey)) throw new ResponseStatusException(
            HttpStatus.FORBIDDEN,
            "This form is not available."
        );
        if (!a.plainUser()) access.require(a, formKey, Perm.EDIT);
        Object entity = toEntity(form, data, a, null);
        em.persist(entity);
        flush();
        Long recordId = (Long) em.getEntityManagerFactory().getPersistenceUnitUtil().getIdentifier(entity);
        AppFormSubmission s = new AppFormSubmission();
        s.formKey = formKey;
        s.recordId = recordId;
        s.owner = a.user();
        s.status = settings.flag("approvalWorkflow") ? AppFormSubmission.PENDING : AppFormSubmission.APPROVED;
        s.createdAt = s.updatedAt = Instant.now();
        submissions.save(s);
        record(s, a, "CREATED", null, entity);
        audit.log(a.login(), "SUBMISSION_CREATED", form.name(), s.id, null);
        return view(s, a, entity);
    }

    @Transactional(readOnly = true)
    public View get(Long id) {
        Actor a = access.current();
        AppFormSubmission s = visible(a, id);
        return view(s, a, load(s));
    }

    public View update(Long id, JsonNode data) {
        Actor a = access.current();
        AppFormSubmission s = visible(a, id);
        if (!permissions(a, s).canEdit()) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You may not edit this submission.");
        Form form = FormRegistry.get(s.formKey);
        Object entity = toEntity(form, data, a, s);
        setId(entity, s.recordId);
        entity = em.merge(entity);
        flush();
        if (a.plainUser() && settings.flag("approvalWorkflow") && !AppFormSubmission.PENDING.equals(s.status)) {
            s.status = AppFormSubmission.PENDING; // changed data must be reviewed again
            s.reviewedAt = null;
            s.reviewedBy = null;
            s.reviewComment = null;
        }
        s.updatedAt = Instant.now();
        submissions.save(s);
        record(s, a, "UPDATED", null, entity);
        audit.log(a.login(), "SUBMISSION_UPDATED", form.name(), s.id, null);
        return view(s, a, entity);
    }

    public View review(Long id, String status, String comment) {
        Actor a = access.current();
        AppFormSubmission s = visible(a, id);
        if (!permissions(a, s).canApprove()) throw new ResponseStatusException(
            HttpStatus.FORBIDDEN,
            "You may not approve or reject this submission."
        );
        if (
            !AppFormSubmission.APPROVED.equals(status) &&
            !AppFormSubmission.REJECTED.equals(status) &&
            !AppFormSubmission.PENDING.equals(status)
        ) {
            throw FieldErrorsException.single("status", "Status must be APPROVED, REJECTED or PENDING.");
        }
        if (comment != null && comment.length() > 1000) throw FieldErrorsException.single(
            "comment",
            "The comment must be at most 1000 characters."
        );
        s.status = status;
        s.reviewComment = comment == null || comment.isBlank() ? null : comment.trim();
        s.reviewedBy = a.login();
        s.reviewedAt = s.updatedAt = Instant.now();
        submissions.save(s);
        record(s, a, status, s.reviewComment, null);
        audit.log(a.login(), "SUBMISSION_" + status, FormRegistry.get(s.formKey).name(), s.id, s.reviewComment);
        return view(s, a, load(s));
    }

    public void delete(Long id) {
        Actor a = access.current();
        AppFormSubmission s = visible(a, id);
        if (!permissions(a, s).canDelete()) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You may not delete this submission.");
        for (Form other : FormRegistry.all()) {
            for (Field f : other.fields()) {
                if (s.formKey.equals(f.refForm())) {
                    Long n = em
                        .createQuery(
                            "select count(e) from " + other.entity().getSimpleName() + " e where e." + f.name() + ".id = :id",
                            Long.class
                        )
                        .setParameter("id", s.recordId)
                        .getSingleResult();
                    if (n > 0) throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        n + " " + other.name() + " record(s) refer to this submission. Delete them first."
                    );
                }
            }
        }
        Object entity = em.find(FormRegistry.get(s.formKey).entity(), s.recordId);
        history.deleteAllBySubmissionId(s.id);
        submissions.delete(s);
        if (entity != null) em.remove(entity);
        flush();
        audit.log(a.login(), "SUBMISSION_DELETED", FormRegistry.get(s.formKey).name(), s.id, "owner " + s.owner.getEmail());
    }

    // ------------------------------------------------------------------ search, export, options

    @Transactional(readOnly = true)
    public Page<Summary> search(String formKey, String status, String q, Long ownerId, int page, int size, String sort) {
        Actor a = access.current();
        Set<String> scope = a.plainUser() ? FormRegistry.keys() : access.adminForms(a);
        if (formKey != null && !formKey.isBlank()) {
            if (!scope.contains(formKey)) throw new ResponseStatusException(
                HttpStatus.FORBIDDEN,
                "You may not view submissions of this form."
            );
            scope = Set.of(formKey);
        }
        final Set<String> forms = scope;
        Specification<AppFormSubmission> spec = (root, query, cb) -> {
            List<Predicate> p = new ArrayList<>();
            p.add(forms.isEmpty() ? cb.disjunction() : root.get("formKey").in(forms));
            if (a.plainUser()) p.add(cb.equal(root.get("owner").get("id"), a.user().getId()));
            else if (ownerId != null) p.add(cb.equal(root.get("owner").get("id"), ownerId));
            if (status != null && !status.isBlank()) p.add(cb.equal(root.get("status"), status));
            if (q != null && !q.isBlank()) {
                String like = "%" + q.trim().toLowerCase() + "%";
                var owner = root.get("owner");
                List<Predicate> any = new ArrayList<>(
                    List.of(
                        cb.like(cb.lower(owner.get("email")), like),
                        cb.like(cb.lower(owner.get("firstName")), like),
                        cb.like(cb.lower(owner.get("lastName")), like)
                    )
                );
                if (q.trim().matches("\\d{1,18}")) any.add(cb.equal(root.get("id"), Long.valueOf(q.trim())));
                p.add(cb.or(any.toArray(Predicate[]::new)));
            }
            return cb.and(p.toArray(Predicate[]::new));
        };
        String[] parts = sort == null ? new String[] { "createdAt", "desc" } : sort.split(",");
        String prop = SORTABLE.contains(parts[0]) ? parts[0] : "createdAt";
        Sort.Direction dir = parts.length > 1 && "asc".equalsIgnoreCase(parts[1]) ? Sort.Direction.ASC : Sort.Direction.DESC;
        PageRequest pr = PageRequest.of(
            Math.max(0, page),
            Math.min(Math.max(1, size), 100),
            Sort.by(dir, prop).and(Sort.by(Sort.Direction.DESC, "id"))
        );
        return submissions.findAll(spec, pr).map(s -> summary(s, load(s)));
    }

    @Transactional(readOnly = true)
    public String exportCsv(String formKey) {
        Actor a = access.current();
        access.require(a, formKey, Perm.EXPORT);
        Form form = FormRegistry.get(formKey);
        List<Field> fields = form
            .fields()
            .stream()
            .filter(f -> !"AnyBlob".equals(f.javaType()))
            .toList();
        StringBuilder sb = new StringBuilder("submission_id,status,owner_email,submitted_at,updated_at,reviewed_by");
        for (Field f : fields) sb.append(',').append(csv(f.label()));
        sb.append('\n');
        for (AppFormSubmission s : submissions.findAllByFormKey(formKey)) {
            JsonNode d = data(form, load(s));
            sb.append(s.id)
                .append(',')
                .append(s.status)
                .append(',')
                .append(csv(s.owner.getEmail()))
                .append(',')
                .append(s.createdAt)
                .append(',')
                .append(s.updatedAt)
                .append(',')
                .append(csv(s.reviewedBy));
            for (Field f : fields) sb.append(',').append(csv(text(d.get(f.name()))));
            sb.append('\n');
        }
        audit.log(a.login(), "SUBMISSIONS_EXPORTED", form.name(), null, null);
        return sb.toString();
    }

    /** Records of a form that may be linked from another form: users see their own records only. */
    @Transactional(readOnly = true)
    public List<Option> options(String formKey) {
        Actor a = access.current();
        Form form = FormRegistry.get(formKey);
        List<AppFormSubmission> list;
        if (a.plainUser()) list = submissions.findAllByFormKeyAndOwner_Id(formKey, a.user().getId());
        else if (access.can(a, formKey, Perm.VIEW)) list = submissions.findAllByFormKey(formKey);
        else throw new ResponseStatusException(HttpStatus.FORBIDDEN, "You may not view records of this form.");
        String display = form
            .fields()
            .stream()
            .filter(f -> "String".equals(f.javaType()))
            .map(Field::name)
            .findFirst()
            .orElse(null);
        List<Option> out = new ArrayList<>();
        for (AppFormSubmission s : list) {
            JsonNode d = data(form, load(s));
            String label = display == null ? null : text(d.get(display));
            out.add(
                new Option(
                    s.recordId,
                    (label == null || label.isBlank() ? form.name() + " #" + s.id : label) +
                        (a.plainUser() ? "" : " (" + s.owner.getEmail() + ")")
                )
            );
        }
        return out;
    }

    // ------------------------------------------------------------------ helpers

    private AppFormSubmission visible(Actor a, Long id) {
        AppFormSubmission s = submissions
            .findById(id)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Submission not found."));
        boolean ok = a.plainUser() ? s.owner.getId().equals(a.user().getId()) : access.can(a, s.formKey, Perm.VIEW);
        // a stranger gets the same answer as for a missing record, so ids cannot be probed
        if (!ok) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Submission not found.");
        return s;
    }

    public Permissions permissions(Actor a, AppFormSubmission s) {
        if (a.plainUser()) {
            String mode = settings.get("userEdit");
            boolean edit = "always".equals(mode) || ("pending".equals(mode) && AppFormSubmission.PENDING.equals(s.status));
            return new Permissions(edit, false, false);
        }
        return new Permissions(
            access.can(a, s.formKey, Perm.EDIT),
            access.can(a, s.formKey, Perm.APPROVE),
            access.can(a, s.formKey, Perm.DELETE)
        );
    }

    /** JSON → entity, keeping only the form's fields; validates values and links. */
    private Object toEntity(Form form, JsonNode data, Actor a, AppFormSubmission existing) {
        if (data == null || !data.isObject()) throw new ResponseStatusException(
            HttpStatus.BAD_REQUEST,
            "The submission must be a JSON object."
        );
        ObjectNode clean = mapper.createObjectNode();
        Map<String, String> errors = new LinkedHashMap<>();
        for (Field f : form.fields()) {
            JsonNode v = data.get(f.name());
            if (f.refForm() != null) {
                if (v == null || v.isNull()) continue;
                JsonNode idNode = v.isObject() ? v.get("id") : v;
                if (idNode == null || !idNode.canConvertToLong()) {
                    errors.put(f.name(), "Choose a record.");
                    continue;
                }
                long refId = idNode.asLong();
                AppFormSubmission target = submissions.findByFormKeyAndRecordId(f.refForm(), refId).orElse(null);
                boolean allowed =
                    target != null &&
                    (a.plainUser() ? target.owner.getId().equals(a.user().getId()) : access.can(a, f.refForm(), Perm.VIEW));
                if (!allowed) errors.put(f.name(), "Choose one of the available " + FormRegistry.get(f.refForm()).name() + " records.");
                else clean.putObject(f.name()).put("id", refId);
                continue;
            }
            if (v != null && !v.isNull()) clean.set(
                f.name(),
                v.isString() && v.asString().isBlank() && !"String".equals(f.javaType()) ? null : v
            );
            if ("AnyBlob".equals(f.javaType())) {
                JsonNode ct = data.get(f.name() + "ContentType");
                if (ct != null && !ct.isNull()) clean.set(f.name() + "ContentType", ct);
            }
        }
        Object entity;
        try {
            entity = mapper.treeToValue(clean, form.entity());
        } catch (RuntimeException e) {
            throw new FieldErrorsException(
                "Some values have the wrong format.",
                Map.of(firstField(form, e.getMessage()), "This value has the wrong format.")
            );
        }
        for (ConstraintViolation<Object> v : validator.validate(entity)) {
            String field = v.getPropertyPath().iterator().next().getName();
            Field meta = form
                .fields()
                .stream()
                .filter(f -> f.name().equals(field))
                .findFirst()
                .orElse(null);
            String label = meta == null ? field : meta.label();
            String msg = v.getMessage();
            if (msg.startsWith("must match")) msg =
                meta != null && meta.patternMessage() != null ? meta.patternMessage() : label + " does not have the required format.";
            else if (msg.startsWith("must not be null") || msg.startsWith("must not be blank")) msg = label + " is required.";
            else msg = label + " " + msg + ".";
            errors.putIfAbsent(field, msg);
        }
        if (!errors.isEmpty()) throw new FieldErrorsException("Please correct the highlighted fields.", errors);
        return entity;
    }

    private static String firstField(Form form, String message) {
        if (message != null) for (Field f : form.fields()) if (message.contains("\"" + f.name() + "\"")) return f.name();
        return form.fields().getFirst().name();
    }

    private void flush() {
        try {
            em.flush();
        } catch (PersistenceException | DataIntegrityViolationException e) {
            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "The database rejected the change (a value is not allowed or a linked record is missing)."
            );
        }
    }

    private static void setId(Object entity, Long id) {
        try {
            entity.getClass().getMethod("setId", Long.class).invoke(entity, id);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private Object load(AppFormSubmission s) {
        return em.find(FormRegistry.get(s.formKey).entity(), s.recordId);
    }

    /** Entity → JSON; linked records are reduced to their id and display value. */
    private JsonNode data(Form form, Object entity) {
        ObjectNode out = mapper.createObjectNode();
        if (entity == null) return out;
        JsonNode full = mapper.valueToTree(entity);
        for (Field f : form.fields()) {
            JsonNode v = full.get(f.name());
            if (f.refForm() != null && v != null && v.isObject()) {
                ObjectNode ref = out.putObject(f.name());
                ref.set("id", v.get("id"));
                if (f.displayField() != null && v.has(f.displayField())) ref.set("label", v.get(f.displayField()));
            } else if (v != null) out.set(f.name(), v);
            if ("AnyBlob".equals(f.javaType()) && full.has(f.name() + "ContentType")) out.set(
                f.name() + "ContentType",
                full.get(f.name() + "ContentType")
            );
        }
        return out;
    }

    private View view(AppFormSubmission s, Actor a, Object entity) {
        Form form = FormRegistry.get(s.formKey);
        List<HistoryItem> items = history
            .findAllBySubmission_IdOrderByCreatedAtAsc(s.id)
            .stream()
            .map(h ->
                new HistoryItem(
                    a.plainUser() && !h.actor.equals(a.login()) ? "Administrator" : h.actor,
                    h.action,
                    h.status,
                    h.comment,
                    h.createdAt
                )
            )
            .toList();
        return new View(
            s.id,
            s.formKey,
            form.name(),
            s.recordId,
            s.status,
            s.reviewComment,
            a.plainUser() ? null : s.reviewedBy,
            s.reviewedAt,
            s.createdAt,
            s.updatedAt,
            owner(s.owner),
            data(form, entity),
            form
                .fields()
                .stream()
                .map(f -> new FieldInfo(f.name(), f.label(), f.type(), f.refForm()))
                .toList(),
            permissions(a, s),
            items
        );
    }

    private Summary summary(AppFormSubmission s, Object entity) {
        Form form = FormRegistry.get(s.formKey);
        JsonNode d = data(form, entity);
        Map<String, Object> preview = new LinkedHashMap<>();
        for (Field f : form.fields()) {
            if (preview.size() == 3) break;
            if ("AnyBlob".equals(f.javaType()) || "password".equals(f.type())) continue;
            preview.put(f.label(), text(d.get(f.name())));
        }
        return new Summary(s.id, s.formKey, form.name(), s.status, owner(s.owner), s.createdAt, s.updatedAt, preview);
    }

    private static Owner owner(User u) {
        return new Owner(u.getId(), u.getEmail(), u.getFirstName(), u.getLastName());
    }

    private void record(AppFormSubmission s, Actor a, String action, String comment, Object entity) {
        SubmissionHistory h = new SubmissionHistory();
        h.submission = s;
        h.actor = a.login();
        h.action = action;
        h.status = s.status;
        h.comment = comment;
        h.dataJson = entity == null ? null : mapper.writeValueAsString(data(FormRegistry.get(s.formKey), entity));
        h.createdAt = Instant.now();
        history.save(h);
    }

    private static String text(JsonNode v) {
        if (v == null || v.isNull()) return "";
        if (v.isObject()) return v.has("label") ? v.get("label").asString() : v.path("id").asString();
        return v.asString();
    }

    private static String csv(String s) {
        if (s == null) return "";
        String x = s.matches("^[=+\\-@\\t\\r].*") ? "'" + s : s; // keep spreadsheet formulas inert
        return x.matches("(?s).*[\",\\n\\r].*") ? "\"" + x.replace("\"", "\"\"") + "\"" : x;
    }
}
