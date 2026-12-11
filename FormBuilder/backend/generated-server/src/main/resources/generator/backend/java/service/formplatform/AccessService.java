package __PKG__.service.formplatform;

import __PKG__.domain.AdminFormPermission;
import __PKG__.domain.AppForm;
import __PKG__.domain.Authority;
import __PKG__.domain.User;
import __PKG__.repository.AdminFormPermissionRepository;
import __PKG__.repository.AppFormRepository;
import __PKG__.repository.UserRepository;
import __PKG__.security.SecurityUtils;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Who is calling and what they may do. Every service checks permissions here; Angular guards are only cosmetic. */
@Service
@Transactional(readOnly = true)
public class AccessService {

    public static final String SUPER_ADMIN = "ROLE_SUPER_ADMIN";
    public static final String ADMIN = "ROLE_ADMIN";
    public static final String USER = "ROLE_USER";

    public enum Perm {
        VIEW,
        EDIT,
        APPROVE,
        DELETE,
        EXPORT,
    }

    public record Actor(User user, Set<String> roles) {
        public boolean superAdmin() {
            return roles.contains(SUPER_ADMIN);
        }

        public boolean admin() {
            return roles.contains(ADMIN) && !superAdmin();
        }

        public boolean plainUser() {
            return !roles.contains(ADMIN) && !superAdmin();
        }

        public String login() {
            return user.getLogin();
        }

        public String role() {
            return superAdmin() ? "SUPER_ADMIN" : admin() ? "ADMIN" : "USER";
        }
    }

    private final UserRepository userRepository;
    private final AdminFormPermissionRepository permissionRepository;
    private final AppFormRepository formRepository;

    public AccessService(
        UserRepository userRepository,
        AdminFormPermissionRepository permissionRepository,
        AppFormRepository formRepository
    ) {
        this.userRepository = userRepository;
        this.permissionRepository = permissionRepository;
        this.formRepository = formRepository;
    }

    /** The signed-in, still active user. Deactivated accounts lose access immediately, even with a valid token. */
    public Actor current() {
        String login = SecurityUtils.getCurrentUserLogin().orElseThrow(() ->
            new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in first.")
        );
        User user = userRepository
            .findOneWithAuthoritiesByLogin(login)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in first."));
        if (!user.isActivated()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "This account is deactivated.");
        return new Actor(user, user.getAuthorities().stream().map(Authority::getName).collect(Collectors.toSet()));
    }

    public static Set<String> roles(User user) {
        return user.getAuthorities().stream().map(Authority::getName).collect(Collectors.toSet());
    }

    public Actor requireSuperAdmin() {
        Actor a = current();
        if (!a.superAdmin()) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Super Admin only.");
        return a;
    }

    public Actor requireAdminOrSuper() {
        Actor a = current();
        if (a.plainUser()) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Administrators only.");
        return a;
    }

    public Map<String, AdminFormPermission> permissions(Actor a) {
        return permissionRepository
            .findAllByAdmin_Id(a.user().getId())
            .stream()
            .collect(Collectors.toMap(p -> p.formKey, Function.identity(), (x, y) -> x));
    }

    public boolean can(Actor a, String formKey, Perm perm) {
        if (a.superAdmin()) return true;
        if (!a.admin()) return false;
        AdminFormPermission p = permissionRepository.findByAdmin_IdAndFormKey(a.user().getId(), formKey).orElse(null);
        if (p == null || !p.canView) return false;
        return switch (perm) {
            case VIEW -> true;
            case EDIT -> p.canEdit;
            case APPROVE -> p.canApprove;
            case DELETE -> p.canDelete;
            case EXPORT -> p.canExport;
        };
    }

    public void require(Actor a, String formKey, Perm perm) {
        if (!can(a, formKey, perm)) throw new ResponseStatusException(
            HttpStatus.FORBIDDEN,
            "You do not have permission to " + perm.name().toLowerCase() + " submissions of this form."
        );
    }

    /** Forms whose submissions the actor may see as an administrator (all for the Super Admin). */
    public Set<String> adminForms(Actor a) {
        if (a.superAdmin()) return FormRegistry.keys();
        if (!a.admin()) return Set.of();
        return permissionRepository
            .findAllByAdmin_Id(a.user().getId())
            .stream()
            .filter(p -> p.canView)
            .map(p -> p.formKey)
            .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    public boolean formEnabled(String formKey) {
        return formRepository
            .findById(formKey)
            .map(f -> f.enabled)
            .orElse(false);
    }

    public Set<String> enabledForms() {
        return formRepository
            .findAllByOrderBySortOrderAsc()
            .stream()
            .filter(f -> f.enabled)
            .map(f -> f.formKey)
            .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    public AppForm form(String formKey) {
        return formRepository.findById(formKey).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Form not found."));
    }
}
