package __PKG__.service.formplatform;

import __PKG__.domain.AppUserProfile;
import __PKG__.domain.Authority;
import __PKG__.domain.PasswordResetToken;
import __PKG__.domain.User;
import __PKG__.repository.AppUserProfileRepository;
import __PKG__.repository.AuthorityRepository;
import __PKG__.repository.UserRepository;
import __PKG__.service.formplatform.AccessService.Actor;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.authentication.builders.AuthenticationManagerBuilder;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Registration, login for the three portals, profile, password change, forgotten password and e-mail verification. */
@Service
@Transactional
public class AccountService {

    private static final int MAX_FAILURES = 5;
    private static final Duration LOCK = Duration.ofMinutes(15);

    public record RegisterRequest(
        String firstName,
        String lastName,
        String email,
        String mobile,
        String password,
        String confirmPassword,
        Boolean acceptTerms
    ) {}

    public record LoginRequest(String email, String password, String portal) {}

    public record ProfileRequest(String firstName, String lastName, String mobile) {}

    public record Me(
        Long id,
        String email,
        String firstName,
        String lastName,
        String mobile,
        String role,
        List<String> roles,
        Instant createdAt
    ) {}

    /** The web layer turns the authentication into a JWT. */
    public record LoginResult(Authentication authentication, Me user) {}

    private record Failures(int count, Instant lockedUntil) {}

    private final Map<String, Failures> failures = new ConcurrentHashMap<>();

    private final UserRepository userRepository;
    private final AuthorityRepository authorityRepository;
    private final AppUserProfileRepository profileRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManagerBuilder authenticationManagerBuilder;
    private final SettingsService settings;
    private final AuditService audit;
    private final AccessService access;
    private final MailLinkService links;

    public AccountService(
        UserRepository userRepository,
        AuthorityRepository authorityRepository,
        AppUserProfileRepository profileRepository,
        PasswordEncoder passwordEncoder,
        AuthenticationManagerBuilder authenticationManagerBuilder,
        SettingsService settings,
        AuditService audit,
        AccessService access,
        MailLinkService links
    ) {
        this.userRepository = userRepository;
        this.authorityRepository = authorityRepository;
        this.profileRepository = profileRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManagerBuilder = authenticationManagerBuilder;
        this.settings = settings;
        this.audit = audit;
        this.access = access;
        this.links = links;
    }

    // ------------------------------------------------------------------ registration

    public Map<String, Object> register(RegisterRequest r) {
        settings.requireEnabled("registrationEnabled", "Registration is closed.");
        Map<String, String> errors = new LinkedHashMap<>();
        String email = r.email() == null ? "" : r.email().trim().toLowerCase(Locale.ROOT);
        required(errors, "firstName", r.firstName(), "First name", 50);
        required(errors, "lastName", r.lastName(), "Last name", 50);
        if (!email.matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$") || email.length() > 254) errors.put("email", "Enter a valid e-mail address.");
        else if (userRepository.findOneByEmailIgnoreCase(email).isPresent()) errors.put(
            "email",
            "An account with this e-mail address already exists."
        );
        String mobileMode = settings.get("mobileField");
        String mobile = r.mobile() == null ? "" : r.mobile().trim();
        if ("required".equals(mobileMode) && mobile.isEmpty()) errors.put("mobile", "Mobile number is required.");
        if (!mobile.isEmpty() && !mobile.matches("^\\+?[0-9\\s\\-()]{7,20}$")) errors.put("mobile", "Enter a valid mobile number.");
        List<String> problems = settings.passwordProblems(r.password());
        if (!problems.isEmpty()) errors.put("password", "The password needs " + String.join(", ", problems) + ".");
        if (r.password() == null || !r.password().equals(r.confirmPassword())) errors.put("confirmPassword", "The passwords do not match.");
        if (settings.flag("termsRequired") && !Boolean.TRUE.equals(r.acceptTerms())) errors.put(
            "acceptTerms",
            "You must accept the terms and conditions."
        );
        if (!errors.isEmpty()) throw new FieldErrorsException("Please correct the highlighted fields.", errors);

        boolean verify = settings.flag("emailVerification");
        User user = createUser(
            email,
            r.firstName().trim(),
            r.lastName().trim(),
            r.password(),
            !verify,
            Set.of(settings.get("defaultUserRole"))
        );
        AppUserProfile profile = profile(user.getId());
        profile.mobile = "hidden".equals(mobileMode) || mobile.isEmpty() ? null : mobile;
        profile.termsAcceptedAt = Boolean.TRUE.equals(r.acceptTerms()) ? Instant.now() : null;
        profile.createdBy = "self-registration";
        profileRepository.save(profile);
        if (verify) links.sendLink(user, PasswordResetToken.VERIFY, Duration.ofHours(24));
        audit.log(user.getLogin(), "REGISTER", "User", user.getId(), verify ? "awaiting e-mail verification" : null);
        return Map.of("verificationRequired", verify);
    }

    public void verifyEmail(String token) {
        PasswordResetToken t = links.consume(token, PasswordResetToken.VERIFY);
        if (t == null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This verification link is invalid or has expired.");
        t.user.setActivated(true);
        userRepository.save(t.user);
        audit.log(t.user.getLogin(), "VERIFY_EMAIL", "User", t.user.getId(), null);
    }

    /** Creates an account; used by registration, the Super Admin (administrators) and the bootstrap (Super Admin). */
    public User createUser(String email, String firstName, String lastName, String password, boolean activated, Set<String> roles) {
        if (userRepository.findOneByEmailIgnoreCase(email).isPresent()) throw FieldErrorsException.single(
            "email",
            "An account with this e-mail address already exists."
        );
        User user = new User();
        user.setLogin(loginFor(email));
        user.setEmail(email);
        user.setFirstName(firstName);
        user.setLastName(lastName);
        user.setPassword(passwordEncoder.encode(password));
        user.setActivated(activated);
        user.setLangKey("en");
        Set<Authority> authorities = new HashSet<>();
        for (String role : roles)
            authorities.add(authorityRepository.findById(role).orElseThrow(() -> new IllegalStateException("Missing authority " + role)));
        user.setAuthorities(authorities);
        return userRepository.saveAndFlush(user);
    }

    public AppUserProfile profile(Long userId) {
        return profileRepository.findById(userId).orElseGet(() -> {
            AppUserProfile p = new AppUserProfile();
            p.userId = userId;
            p.createdAt = Instant.now();
            return p;
        });
    }

    private static String loginFor(String email) {
        return email.length() <= 50
            ? email
            : "u" + UUID.nameUUIDFromBytes(email.getBytes(StandardCharsets.UTF_8)).toString().replace("-", "");
    }

    // ------------------------------------------------------------------ login

    public LoginResult login(LoginRequest r) {
        String email = r.email() == null ? "" : r.email().trim().toLowerCase(Locale.ROOT);
        String portal = r.portal() == null ? "user" : r.portal();
        Failures f = failures.get(email);
        if (f != null && f.lockedUntil() != null && f.lockedUntil().isAfter(Instant.now())) {
            audit.log(email, "LOGIN_LOCKED", "User", null, "portal " + portal);
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "Too many failed attempts. Try again in 15 minutes.");
        }
        Authentication authentication;
        try {
            authentication = authenticationManagerBuilder
                .getObject()
                .authenticate(new UsernamePasswordAuthenticationToken(email, r.password() == null ? "" : r.password()));
        } catch (AuthenticationException e) {
            int count = (f == null ? 0 : f.count()) + 1;
            failures.put(email, new Failures(count, count >= MAX_FAILURES ? Instant.now().plus(LOCK) : null));
            audit.log(email, "LOGIN_FAILED", "User", null, "portal " + portal);
            boolean inactive = e.getMessage() != null && e.getMessage().contains("not activated");
            throw new ResponseStatusException(
                HttpStatus.UNAUTHORIZED,
                inactive
                    ? "This account is not active. Verify your e-mail address or contact an administrator."
                    : "Invalid e-mail address or password."
            );
        }
        failures.remove(email);
        User user = userRepository
            .findOneWithAuthoritiesByEmailIgnoreCase(email)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        Set<String> roles = AccessService.roles(user);
        boolean allowed = switch (portal) {
            case "super-admin" -> roles.contains(AccessService.SUPER_ADMIN);
            case "admin" -> roles.contains(AccessService.ADMIN) &&
                !roles.contains(AccessService.SUPER_ADMIN) &&
                settings.flag("adminDashboard");
            case "user" -> roles.contains(AccessService.USER) && !roles.contains(AccessService.ADMIN);
            default -> false;
        };
        if (!allowed) {
            audit.log(user.getLogin(), "LOGIN_WRONG_PORTAL", "User", user.getId(), "portal " + portal);
            throw new ResponseStatusException(
                HttpStatus.FORBIDDEN,
                "This account cannot sign in here. Use the " + suggestedPortal(roles) + " sign-in page."
            );
        }
        audit.log(user.getLogin(), "LOGIN", "User", user.getId(), "portal " + portal);
        return new LoginResult(authentication, me(user));
    }

    private static String suggestedPortal(Set<String> roles) {
        return roles.contains(AccessService.SUPER_ADMIN) ? "Super Admin" : roles.contains(AccessService.ADMIN) ? "Admin" : "user";
    }

    public void logout() {
        Actor a = access.current();
        audit.log(a.login(), "LOGOUT", "User", a.user().getId(), null);
    }

    // ------------------------------------------------------------------ profile and passwords

    @Transactional(readOnly = true)
    public Me me() {
        return me(access.current().user());
    }

    public Me me(User user) {
        Set<String> roles = AccessService.roles(user);
        String role = roles.contains(AccessService.SUPER_ADMIN) ? "SUPER_ADMIN" : roles.contains(AccessService.ADMIN) ? "ADMIN" : "USER";
        String mobile = profileRepository
            .findById(user.getId())
            .map(p -> p.mobile)
            .orElse(null);
        return new Me(
            user.getId(),
            user.getEmail(),
            user.getFirstName(),
            user.getLastName(),
            mobile,
            role,
            roles.stream().sorted().toList(),
            user.getCreatedDate()
        );
    }

    public Me updateProfile(ProfileRequest r) {
        Actor a = access.current();
        Map<String, String> errors = new LinkedHashMap<>();
        required(errors, "firstName", r.firstName(), "First name", 50);
        required(errors, "lastName", r.lastName(), "Last name", 50);
        String mobile = r.mobile() == null ? "" : r.mobile().trim();
        if ("required".equals(settings.get("mobileField")) && mobile.isEmpty() && a.plainUser()) errors.put(
            "mobile",
            "Mobile number is required."
        );
        if (!mobile.isEmpty() && !mobile.matches("^\\+?[0-9\\s\\-()]{7,20}$")) errors.put("mobile", "Enter a valid mobile number.");
        if (!errors.isEmpty()) throw new FieldErrorsException("Please correct the highlighted fields.", errors);
        User u = a.user();
        u.setFirstName(r.firstName().trim());
        u.setLastName(r.lastName().trim());
        userRepository.save(u);
        AppUserProfile p = profile(u.getId());
        p.mobile = mobile.isEmpty() ? null : mobile;
        profileRepository.save(p);
        audit.log(a.login(), "UPDATE_PROFILE", "User", u.getId(), null);
        return me(u);
    }

    public void changePassword(String currentPassword, String newPassword) {
        Actor a = access.current();
        if (currentPassword == null || !passwordEncoder.matches(currentPassword, a.user().getPassword())) {
            audit.log(a.login(), "CHANGE_PASSWORD_FAILED", "User", a.user().getId(), null);
            throw FieldErrorsException.single("currentPassword", "The current password is not correct.");
        }
        if (currentPassword.equals(newPassword)) throw FieldErrorsException.single(
            "newPassword",
            "Choose a password different from the current one."
        );
        settings.checkPassword("newPassword", newPassword);
        a.user().setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(a.user());
        audit.log(a.login(), "CHANGE_PASSWORD", "User", a.user().getId(), null);
    }

    /** Always succeeds from the caller's point of view, so it cannot be used to find out which e-mails exist. */
    public void forgotPassword(String email) {
        settings.requireEnabled("forgotPassword", "Password reset is disabled. Contact an administrator.");
        String e = email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
        userRepository
            .findOneByEmailIgnoreCase(e)
            .filter(User::isActivated)
            .ifPresent(u -> {
                links.sendLink(u, PasswordResetToken.RESET, Duration.ofMinutes(30));
                audit.log(u.getLogin(), "PASSWORD_RESET_REQUESTED", "User", u.getId(), null);
            });
    }

    public void resetPassword(String token, String newPassword) {
        settings.checkPassword("newPassword", newPassword);
        PasswordResetToken t = links.consume(token, PasswordResetToken.RESET);
        if (t == null || !t.user.isActivated()) throw new ResponseStatusException(
            HttpStatus.BAD_REQUEST,
            "This reset link is invalid, has expired or was already used. Request a new one."
        );
        t.user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(t.user);
        failures.remove(t.user.getEmail());
        audit.log(t.user.getLogin(), "PASSWORD_RESET", "User", t.user.getId(), null);
    }

    private static void required(Map<String, String> errors, String field, String value, String label, int max) {
        if (value == null || value.isBlank()) errors.put(field, label + " is required.");
        else if (value.trim().length() > max) errors.put(field, label + " must be at most " + max + " characters.");
    }
}
