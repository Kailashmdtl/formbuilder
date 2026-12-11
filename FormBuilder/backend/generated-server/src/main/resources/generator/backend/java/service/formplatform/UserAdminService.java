package __PKG__.service.formplatform;

import __PKG__.domain.AppFormSubmission;
import __PKG__.domain.AppUserProfile;
import __PKG__.domain.User;
import __PKG__.repository.AppFormSubmissionRepository;
import __PKG__.repository.AppUserProfileRepository;
import __PKG__.repository.PasswordResetTokenRepository;
import __PKG__.repository.UserRepository;
import __PKG__.service.formplatform.AccessService.Actor;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Registered users (role USER). The Super Admin sees everyone; an administrator sees users who submitted to
 * forms they can view, and may change them only with "manage users".
 */
@Service
@Transactional
public class UserAdminService {

    public record UserView(
        Long id,
        String email,
        String firstName,
        String lastName,
        String mobile,
        boolean activated,
        long submissions,
        Instant createdAt
    ) {}

    public record UserUpdate(String firstName, String lastName, String mobile, Boolean activated) {}

    private final UserRepository userRepository;
    private final AppUserProfileRepository profileRepository;
    private final AppFormSubmissionRepository submissionRepository;
    private final PasswordResetTokenRepository tokenRepository;
    private final AccessService access;
    private final AuditService audit;

    public UserAdminService(
        UserRepository userRepository,
        AppUserProfileRepository profileRepository,
        AppFormSubmissionRepository submissionRepository,
        PasswordResetTokenRepository tokenRepository,
        AccessService access,
        AuditService audit
    ) {
        this.userRepository = userRepository;
        this.profileRepository = profileRepository;
        this.submissionRepository = submissionRepository;
        this.tokenRepository = tokenRepository;
        this.access = access;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public Page<UserView> list(String q, int page, int size) {
        Actor a = access.requireAdminOrSuper();
        Set<Long> visible = a.superAdmin() ? null : visibleUserIds(a);
        String like = q == null ? "" : q.trim().toLowerCase(Locale.ROOT);
        List<UserView> all = userRepository
            .findAll()
            .stream()
            .filter(
                u ->
                    AccessService.roles(u).equals(Set.of(AccessService.USER)) ||
                    (AccessService.roles(u).contains(AccessService.USER) && !AccessService.roles(u).contains(AccessService.ADMIN))
            )
            .filter(u -> visible == null || visible.contains(u.getId()))
            .filter(
                u ->
                    like.isEmpty() ||
                    (u.getEmail() + " " + u.getFirstName() + " " + u.getLastName()).toLowerCase(Locale.ROOT).contains(like)
            )
            .sorted(Comparator.comparing(User::getId).reversed())
            .map(this::view)
            .toList();
        int p = Math.max(0, page),
            s = Math.min(Math.max(1, size), 100);
        int from = Math.min(p * s, all.size());
        return new PageImpl<>(all.subList(from, Math.min(from + s, all.size())), PageRequest.of(p, s), all.size());
    }

    @Transactional(readOnly = true)
    public UserView get(Long id) {
        Actor a = access.requireAdminOrSuper();
        return view(visibleUser(a, id));
    }

    public UserView update(Long id, UserUpdate r) {
        Actor a = access.requireAdminOrSuper();
        User u = visibleUser(a, id);
        if (!a.superAdmin() && !accountCanManage(a)) throw new ResponseStatusException(
            HttpStatus.FORBIDDEN,
            "You may view users but not change them."
        );
        if (r.firstName() != null && !r.firstName().isBlank()) u.setFirstName(r.firstName().trim());
        if (r.lastName() != null && !r.lastName().isBlank()) u.setLastName(r.lastName().trim());
        if (r.activated() != null) u.setActivated(r.activated());
        userRepository.save(u);
        if (r.mobile() != null) {
            if (!r.mobile().isBlank() && !r.mobile().trim().matches("^\\+?[0-9\\s\\-()]{7,20}$")) throw FieldErrorsException.single(
                "mobile",
                "Enter a valid mobile number."
            );
            AppUserProfile p = profileRepository.findById(u.getId()).orElseGet(() -> {
                AppUserProfile x = new AppUserProfile();
                x.userId = u.getId();
                x.createdAt = Instant.now();
                return x;
            });
            p.mobile = r.mobile().isBlank() ? null : r.mobile().trim();
            profileRepository.save(p);
        }
        audit.log(a.login(), "USER_UPDATED", "User", u.getId(), r.activated() == null ? null : "activated=" + r.activated());
        return view(u);
    }

    public void delete(Long id) {
        Actor a = access.requireSuperAdmin();
        User u = visibleUser(a, id);
        if (submissionRepository.countByOwner_Id(u.getId()) > 0) throw new ResponseStatusException(
            HttpStatus.CONFLICT,
            "This user has submissions; deactivate the account instead."
        );
        profileRepository.findById(u.getId()).ifPresent(profileRepository::delete);
        tokenRepository.deleteAll(tokenRepository.findAllByUser_Id(u.getId()));
        userRepository.delete(u);
        audit.log(a.login(), "USER_DELETED", "User", id, u.getEmail());
    }

    private boolean accountCanManage(Actor a) {
        return profileRepository
            .findById(a.user().getId())
            .map(p -> p.canManageUsers)
            .orElse(false);
    }

    private Set<Long> visibleUserIds(Actor a) {
        Set<String> forms = access.adminForms(a);
        if (forms.isEmpty()) return Set.of();
        return submissionRepository
            .findAllByFormKeyIn(forms)
            .stream()
            .map((AppFormSubmission s) -> s.owner.getId())
            .collect(Collectors.toSet());
    }

    private User visibleUser(Actor a, Long id) {
        User u = userRepository.findById(id).orElse(null);
        boolean ok =
            u != null && !AccessService.roles(u).contains(AccessService.ADMIN) && (a.superAdmin() || visibleUserIds(a).contains(id));
        if (!ok) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found.");
        return u;
    }

    private UserView view(User u) {
        String mobile = profileRepository
            .findById(u.getId())
            .map(p -> p.mobile)
            .orElse(null);
        return new UserView(
            u.getId(),
            u.getEmail(),
            u.getFirstName(),
            u.getLastName(),
            mobile,
            u.isActivated(),
            submissionRepository.countByOwner_Id(u.getId()),
            u.getCreatedDate()
        );
    }
}
