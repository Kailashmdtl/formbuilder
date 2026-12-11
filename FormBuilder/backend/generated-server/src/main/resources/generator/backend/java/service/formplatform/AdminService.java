package __PKG__.service.formplatform;

import __PKG__.domain.AdminFormPermission;
import __PKG__.domain.AppUserProfile;
import __PKG__.domain.PasswordResetToken;
import __PKG__.domain.User;
import __PKG__.repository.AdminFormPermissionRepository;
import __PKG__.repository.AppFormSubmissionRepository;
import __PKG__.repository.AppUserProfileRepository;
import __PKG__.repository.PasswordResetTokenRepository;
import __PKG__.repository.SubmissionHistoryRepository;
import __PKG__.repository.UserRepository;
import __PKG__.service.formplatform.AccessService.Actor;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Administrator accounts and their per-form permissions. Super Admin only. */
@Service
@Transactional
public class AdminService {

    public record FormPermission(
        String formKey,
        boolean canView,
        boolean canEdit,
        boolean canApprove,
        boolean canDelete,
        boolean canExport
    ) {}

    public record AdminRequest(
        String email,
        String firstName,
        String lastName,
        String password,
        Boolean activated,
        Boolean canManageUsers,
        List<FormPermission> permissions
    ) {}

    public record AdminView(
        Long id,
        String email,
        String firstName,
        String lastName,
        boolean activated,
        boolean canManageUsers,
        List<FormPermission> permissions,
        long submissionsInScope,
        long reviewsDone,
        String createdBy,
        Instant createdAt
    ) {}

    private final UserRepository userRepository;
    private final AdminFormPermissionRepository permissionRepository;
    private final AppUserProfileRepository profileRepository;
    private final AppFormSubmissionRepository submissionRepository;
    private final SubmissionHistoryRepository historyRepository;
    private final PasswordResetTokenRepository tokenRepository;
    private final AccountService accounts;
    private final AccessService access;
    private final SettingsService settings;
    private final AuditService audit;
    private final MailLinkService links;

    public AdminService(
        UserRepository userRepository,
        AdminFormPermissionRepository permissionRepository,
        AppUserProfileRepository profileRepository,
        AppFormSubmissionRepository submissionRepository,
        SubmissionHistoryRepository historyRepository,
        PasswordResetTokenRepository tokenRepository,
        AccountService accounts,
        AccessService access,
        SettingsService settings,
        AuditService audit,
        MailLinkService links
    ) {
        this.userRepository = userRepository;
        this.permissionRepository = permissionRepository;
        this.profileRepository = profileRepository;
        this.submissionRepository = submissionRepository;
        this.historyRepository = historyRepository;
        this.tokenRepository = tokenRepository;
        this.accounts = accounts;
        this.access = access;
        this.settings = settings;
        this.audit = audit;
        this.links = links;
    }

    @Transactional(readOnly = true)
    public List<AdminView> list() {
        access.requireSuperAdmin();
        return userRepository.findAll().stream().filter(AdminService::isAdmin).map(this::view).toList();
    }

    @Transactional(readOnly = true)
    public AdminView get(Long id) {
        access.requireSuperAdmin();
        return view(admin(id));
    }

    /** Permissions a new administrator gets for each form unless the Super Admin chooses otherwise. */
    @Transactional(readOnly = true)
    public List<FormPermission> defaultPermissions() {
        access.requireSuperAdmin();
        return FormRegistry.all()
            .stream()
            .map(f ->
                new FormPermission(
                    f.key(),
                    settings.flag("adminDefaultView"),
                    settings.flag("adminDefaultEdit"),
                    settings.flag("adminDefaultApprove"),
                    settings.flag("adminDefaultDelete"),
                    settings.flag("adminDefaultExport")
                )
            )
            .toList();
    }

    public AdminView create(AdminRequest r) {
        Actor a = access.requireSuperAdmin();
        Map<String, String> errors = new LinkedHashMap<>();
        String email = r.email() == null ? "" : r.email().trim().toLowerCase(Locale.ROOT);
        if (!email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) errors.put("email", "Enter a valid e-mail address.");
        if (r.firstName() == null || r.firstName().isBlank()) errors.put("firstName", "First name is required.");
        if (r.lastName() == null || r.lastName().isBlank()) errors.put("lastName", "Last name is required.");
        List<String> problems = settings.passwordProblems(r.password());
        if (!problems.isEmpty()) errors.put("password", "The password needs " + String.join(", ", problems) + ".");
        if (!errors.isEmpty()) throw new FieldErrorsException("Please correct the highlighted fields.", errors);
        User u = accounts.createUser(
            email,
            r.firstName().trim(),
            r.lastName().trim(),
            r.password(),
            !Boolean.FALSE.equals(r.activated()),
            Set.of(AccessService.ADMIN)
        );
        AppUserProfile p = accounts.profile(u.getId());
        p.canManageUsers = Boolean.TRUE.equals(r.canManageUsers());
        p.createdBy = a.login();
        profileRepository.save(p);
        savePermissions(u, r.permissions() == null ? defaultPermissions() : r.permissions());
        audit.log(a.login(), "ADMIN_CREATED", "Admin", u.getId(), u.getEmail());
        return view(u);
    }

    public AdminView update(Long id, AdminRequest r) {
        Actor a = access.requireSuperAdmin();
        User u = admin(id);
        if (r.firstName() != null && !r.firstName().isBlank()) u.setFirstName(r.firstName().trim());
        if (r.lastName() != null && !r.lastName().isBlank()) u.setLastName(r.lastName().trim());
        if (r.activated() != null) u.setActivated(r.activated());
        userRepository.save(u);
        if (r.canManageUsers() != null) {
            AppUserProfile p = accounts.profile(u.getId());
            p.canManageUsers = r.canManageUsers();
            profileRepository.save(p);
        }
        if (r.permissions() != null) savePermissions(u, r.permissions());
        audit.log(
            a.login(),
            "ADMIN_UPDATED",
            "Admin",
            u.getId(),
            (r.activated() == null ? "" : "activated=" + r.activated() + " ") + (r.permissions() == null ? "" : "permissions changed")
        );
        return view(u);
    }

    public void delete(Long id) {
        Actor a = access.requireSuperAdmin();
        User u = admin(id);
        if (submissionRepository.countByOwner_Id(u.getId()) > 0) throw new ResponseStatusException(
            HttpStatus.CONFLICT,
            "This administrator owns submissions; deactivate the account instead."
        );
        permissionRepository.deleteAllByAdminId(u.getId());
        profileRepository.deleteById(u.getId());
        tokenRepository.deleteAll(tokenRepository.findAllByUser_Id(u.getId()));
        userRepository.delete(u);
        audit.log(a.login(), "ADMIN_DELETED", "Admin", id, u.getEmail());
    }

    /** Sends the administrator a single-use reset link; the Super Admin never sees or sets their new password. */
    public void sendPasswordReset(Long id) {
        Actor a = access.requireSuperAdmin();
        User u = admin(id);
        links.sendLink(u, PasswordResetToken.RESET, Duration.ofMinutes(30));
        audit.log(a.login(), "ADMIN_PASSWORD_RESET_SENT", "Admin", u.getId(), u.getEmail());
    }

    private void savePermissions(User u, List<FormPermission> list) {
        Map<String, String> errors = new LinkedHashMap<>();
        for (FormPermission p : list)
            if (!FormRegistry.keys().contains(p.formKey())) errors.put("permissions", "Unknown form " + p.formKey());
        if (!errors.isEmpty()) throw new FieldErrorsException("Invalid permissions.", errors);
        permissionRepository.deleteAllByAdminId(u.getId());
        permissionRepository.flush();
        for (FormPermission p : list) {
            if (!p.canView()) continue; // without "view" nothing else is meaningful
            AdminFormPermission e = new AdminFormPermission();
            e.admin = u;
            e.formKey = p.formKey();
            e.canView = true;
            e.canEdit = p.canEdit();
            e.canApprove = p.canApprove();
            e.canDelete = p.canDelete();
            e.canExport = p.canExport();
            permissionRepository.save(e);
        }
    }

    private User admin(Long id) {
        User u = userRepository
            .findById(id)
            .filter(AdminService::isAdmin)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Administrator not found."));
        return u;
    }

    static boolean isAdmin(User u) {
        Set<String> roles = AccessService.roles(u);
        return roles.contains(AccessService.ADMIN) && !roles.contains(AccessService.SUPER_ADMIN);
    }

    private AdminView view(User u) {
        List<AdminFormPermission> perms = permissionRepository.findAllByAdmin_Id(u.getId());
        List<FormPermission> list = new ArrayList<>();
        for (var f : FormRegistry.all()) {
            AdminFormPermission p = perms
                .stream()
                .filter(x -> x.formKey.equals(f.key()))
                .findFirst()
                .orElse(null);
            list.add(
                p == null
                    ? new FormPermission(f.key(), false, false, false, false, false)
                    : new FormPermission(f.key(), p.canView, p.canEdit, p.canApprove, p.canDelete, p.canExport)
            );
        }
        List<String> keys = perms
            .stream()
            .filter(p -> p.canView)
            .map(p -> p.formKey)
            .toList();
        long inScope = keys.isEmpty() ? 0 : submissionRepository.findAllByFormKeyIn(keys).size();
        long reviews = historyRepository.countByActorAndActionIn(u.getLogin(), List.of("APPROVED", "REJECTED", "PENDING", "UPDATED"));
        AppUserProfile p = profileRepository.findById(u.getId()).orElse(null);
        return new AdminView(
            u.getId(),
            u.getEmail(),
            u.getFirstName(),
            u.getLastName(),
            u.isActivated(),
            p != null && p.canManageUsers,
            list,
            inScope,
            reviews,
            p == null ? null : p.createdBy,
            u.getCreatedDate()
        );
    }
}
