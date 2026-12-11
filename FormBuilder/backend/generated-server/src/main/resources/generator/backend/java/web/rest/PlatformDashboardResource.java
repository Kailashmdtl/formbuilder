package __PKG__.web.rest;

import __PKG__.domain.AuditLog;
import __PKG__.repository.AuditLogRepository;
import __PKG__.service.formplatform.AccessService;
import __PKG__.service.formplatform.DashboardService;
import __PKG__.service.formplatform.SettingsService;
import java.util.List;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

/** Dashboards, audit logs and system settings. */
@RestController
@RequestMapping("/api")
public class PlatformDashboardResource {

    private final DashboardService dashboards;
    private final AccessService access;
    private final AuditLogRepository auditLogs;
    private final SettingsService settings;
    private final __PKG__.service.formplatform.AuditService audit;

    public PlatformDashboardResource(
        DashboardService dashboards,
        AccessService access,
        AuditLogRepository auditLogs,
        SettingsService settings,
        __PKG__.service.formplatform.AuditService audit
    ) {
        this.dashboards = dashboards;
        this.access = access;
        this.auditLogs = auditLogs;
        this.settings = settings;
        this.audit = audit;
    }

    @GetMapping("/dashboard/user")
    public Map<String, Object> user() {
        return dashboards.user();
    }

    @GetMapping("/dashboard/admin")
    public Map<String, Object> admin() {
        if (!settings.flag("adminDashboard") && !access.current().superAdmin()) throw new ResponseStatusException(
            HttpStatus.FORBIDDEN,
            "The admin dashboard is disabled."
        );
        return dashboards.admin();
    }

    @GetMapping("/dashboard/super-admin")
    public Map<String, Object> superAdmin() {
        return dashboards.superAdmin();
    }

    /** Super Admin: everyone's activity. Administrators: only their own. Users: forbidden. */
    @GetMapping("/audit-logs")
    @Transactional(readOnly = true)
    public ResponseEntity<List<AuditLog>> auditLogs(
        @RequestParam(required = false) String actor,
        @RequestParam(required = false) String action,
        @RequestParam(required = false) String entityType,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "50") int size
    ) {
        var a = access.requireAdminOrSuper();
        String who = a.superAdmin() ? blankToNull(actor) : a.login();
        Page<AuditLog> p = auditLogs.search(
            who,
            blankToNull(action),
            blankToNull(entityType),
            PageRequest.of(Math.max(0, page), Math.min(Math.max(1, size), 200))
        );
        return ResponseEntity.ok().header("X-Total-Count", String.valueOf(p.getTotalElements())).body(p.getContent());
    }

    @GetMapping("/settings/public")
    public Map<String, String> publicSettings() {
        return settings.publicSettings();
    }

    @GetMapping("/settings")
    public Map<String, String> allSettings() {
        access.requireSuperAdmin();
        return settings.all();
    }

    @PutMapping("/settings")
    public Map<String, String> updateSettings(@RequestBody Map<String, String> body) {
        var a = access.requireSuperAdmin();
        Map<String, String> result = settings.update(body);
        audit.log(a.login(), "SETTINGS_UPDATED", "Settings", null, String.join(", ", body.keySet()));
        return result;
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s;
    }
}
