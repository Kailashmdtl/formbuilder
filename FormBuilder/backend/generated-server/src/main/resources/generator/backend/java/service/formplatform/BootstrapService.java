package __PKG__.service.formplatform;

import __PKG__.domain.AppForm;
import __PKG__.repository.AppFormRepository;
import __PKG__.repository.UserRepository;
import java.security.SecureRandom;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * On start-up: registers the generated forms, and provisions the first Super Admin when none exists, from
 * {@code APP_SUPER_ADMIN_EMAIL} / {@code APP_SUPER_ADMIN_PASSWORD}. Without a configured password a random one is
 * generated and printed once in the log. There is no built-in default password.
 */
@Service
public class BootstrapService {

    private static final Logger LOG = LoggerFactory.getLogger(BootstrapService.class);

    private final AppFormRepository formRepository;
    private final UserRepository userRepository;
    private final AccountService accounts;
    private final AuditService audit;
    private final SettingsService settings;
    private final String email;
    private final String password;

    public BootstrapService(
        AppFormRepository formRepository,
        UserRepository userRepository,
        AccountService accounts,
        AuditService audit,
        SettingsService settings,
        @Value("${app.auth.super-admin.email:superadmin@localhost}") String email,
        @Value("${app.auth.super-admin.password:}") String password
    ) {
        this.formRepository = formRepository;
        this.userRepository = userRepository;
        this.accounts = accounts;
        this.audit = audit;
        this.settings = settings;
        this.email = email;
        this.password = password;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void bootstrap() {
        int order = 0;
        for (var f : FormRegistry.all()) {
            order++;
            if (formRepository.existsById(f.key())) continue;
            AppForm form = new AppForm();
            form.formKey = f.key();
            form.name = f.name();
            form.description = f.description();
            form.enabled = true;
            form.sortOrder = order;
            formRepository.save(form);
        }
        boolean hasSuperAdmin = userRepository
            .findAll()
            .stream()
            .anyMatch(u -> AccessService.roles(u).contains(AccessService.SUPER_ADMIN));
        if (hasSuperAdmin) return;
        String pw = password;
        boolean generated = pw == null || pw.isBlank();
        if (generated) pw = randomPassword();
        else if (!settings.passwordProblems(pw).isEmpty()) {
            throw new IllegalStateException(
                "APP_SUPER_ADMIN_PASSWORD does not meet the password policy: needs " + String.join(", ", settings.passwordProblems(pw))
            );
        }
        var user = accounts.createUser(
            email.trim().toLowerCase(),
            "Super",
            "Admin",
            pw,
            true,
            Set.of(AccessService.SUPER_ADMIN, AccessService.ADMIN)
        );
        audit.log("system", "SUPER_ADMIN_PROVISIONED", "User", user.getId(), user.getEmail());
        if (generated) {
            LOG.warn(
                "\n----------------------------------------------------------\n" +
                    "  Super Admin created: {}\n  One-time generated password: {}\n" +
                    "  Sign in at /super-admin/login and change it now. Set APP_SUPER_ADMIN_EMAIL and\n" +
                    "  APP_SUPER_ADMIN_PASSWORD before the first start to choose them yourself.\n" +
                    "----------------------------------------------------------",
                user.getEmail(),
                pw
            );
        } else {
            LOG.info("Super Admin {} provisioned from configuration.", user.getEmail());
        }
    }

    private static String randomPassword() {
        String upper = "ABCDEFGHJKLMNPQRSTUVWXYZ",
            lower = "abcdefghijkmnpqrstuvwxyz",
            digits = "23456789",
            special = "!#%+=?@";
        String all = upper + lower + digits + special;
        SecureRandom r = new SecureRandom();
        StringBuilder sb = new StringBuilder();
        sb.append(upper.charAt(r.nextInt(upper.length()))).append(lower.charAt(r.nextInt(lower.length())));
        sb.append(digits.charAt(r.nextInt(digits.length()))).append(special.charAt(r.nextInt(special.length())));
        for (int i = 0; i < 16; i++) sb.append(all.charAt(r.nextInt(all.length())));
        return sb.toString();
    }
}
