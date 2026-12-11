package __PKG__.service.formplatform;

import __PKG__.domain.AuditLog;
import __PKG__.repository.AppFormSubmissionRepository;
import __PKG__.repository.AuditLogRepository;
import __PKG__.repository.UserRepository;
import __PKG__.service.formplatform.AccessService.Actor;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class DashboardService {

    public record FormStat(String formKey, String name, boolean enabled, long total, long pending, long approved, long rejected) {}

    public record Totals(long total, long pending, long approved, long rejected) {}

    private final AppFormSubmissionRepository submissions;
    private final UserRepository users;
    private final AuditLogRepository auditLogs;
    private final AccessService access;
    private final SubmissionService submissionService;

    public DashboardService(
        AppFormSubmissionRepository submissions,
        UserRepository users,
        AuditLogRepository auditLogs,
        AccessService access,
        SubmissionService submissionService
    ) {
        this.submissions = submissions;
        this.users = users;
        this.auditLogs = auditLogs;
        this.access = access;
        this.submissionService = submissionService;
    }

    public Map<String, Object> user() {
        Actor a = access.current();
        List<FormStat> stats = stats(submissions.countsForOwner(a.user().getId()), access.enabledForms());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("totals", totals(stats));
        out.put("forms", stats);
        out.put("recent", submissionService.search(null, null, null, null, 0, 10, "createdAt,desc").getContent());
        return out;
    }

    public Map<String, Object> admin() {
        Actor a = access.requireAdminOrSuper();
        Set<String> forms = access.adminForms(a);
        List<FormStat> stats = stats(submissions.countsAll(), forms);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("totals", totals(stats));
        out.put("totalForms", forms.size());
        out.put("totalUsers", forms.isEmpty() ? 0 : submissions.countOwnersIn(forms));
        out.put("forms", stats);
        out.put(
            "permissions",
            a.superAdmin()
                ? null
                : access
                      .permissions(a)
                      .values()
                      .stream()
                      .map(p ->
                          Map.of(
                              "formKey",
                              p.formKey,
                              "canEdit",
                              p.canEdit,
                              "canApprove",
                              p.canApprove,
                              "canDelete",
                              p.canDelete,
                              "canExport",
                              p.canExport
                          )
                      )
                      .toList()
        );
        out.put(
            "recent",
            forms.isEmpty() ? List.of() : submissionService.search(null, null, null, null, 0, 10, "createdAt,desc").getContent()
        );
        return out;
    }

    public Map<String, Object> superAdmin() {
        access.requireSuperAdmin();
        Map<String, Object> out = admin();
        long admins = 0,
            regular = 0;
        for (var u : users.findAll()) {
            Set<String> roles = AccessService.roles(u);
            if (roles.contains(AccessService.SUPER_ADMIN)) continue;
            if (roles.contains(AccessService.ADMIN)) admins++;
            else if (roles.contains(AccessService.USER)) regular++;
        }
        out.put("totalAdmins", admins);
        out.put("totalUsers", regular);
        List<AuditLog> recentActivity = auditLogs.search(null, null, null, PageRequest.of(0, 10)).getContent();
        out.put("recentActivity", recentActivity);
        return out;
    }

    private static List<FormStat> stats(List<Object[]> rows, Set<String> forms) {
        List<FormStat> out = new ArrayList<>();
        for (var f : FormRegistry.all()) {
            if (!forms.contains(f.key())) continue;
            long p = 0,
                ap = 0,
                r = 0;
            for (Object[] row : rows) {
                if (!f.key().equals(row[0])) continue;
                long n = ((Number) row[2]).longValue();
                switch (String.valueOf(row[1])) {
                    case "PENDING" -> p += n;
                    case "APPROVED" -> ap += n;
                    case "REJECTED" -> r += n;
                    default -> {
                    }
                }
            }
            out.add(new FormStat(f.key(), f.name(), true, p + ap + r, p, ap, r));
        }
        return out;
    }

    private static Totals totals(List<FormStat> stats) {
        long p = 0,
            a = 0,
            r = 0;
        for (FormStat s : stats) {
            p += s.pending();
            a += s.approved();
            r += s.rejected();
        }
        return new Totals(p + a + r, p, a, r);
    }
}
