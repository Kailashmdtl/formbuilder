package __PKG__.service.formplatform;

import __PKG__.domain.PasswordResetToken;
import __PKG__.domain.User;
import __PKG__.repository.PasswordResetTokenRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Issues single-use tokens (only their SHA-256 hash is stored) and e-mails the link. With
 * {@code app.auth.log-links=true} (development profile only) the link is also written to the log.
 */
@Service
@Transactional
public class MailLinkService {

    private static final Logger LOG = LoggerFactory.getLogger(MailLinkService.class);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final PasswordResetTokenRepository tokenRepository;
    private final ObjectProvider<JavaMailSender> mailSender;
    private final String frontendUrl;
    private final String from;
    private final boolean logLinks;

    public MailLinkService(
        PasswordResetTokenRepository tokenRepository,
        ObjectProvider<JavaMailSender> mailSender,
        @Value("${app.auth.frontend-url:http://localhost:4200}") String frontendUrl,
        @Value("${jhipster.mail.from:noreply@localhost}") String from,
        @Value("${app.auth.log-links:false}") boolean logLinks
    ) {
        this.tokenRepository = tokenRepository;
        this.mailSender = mailSender;
        this.frontendUrl = frontendUrl.replaceAll("/+$", "");
        this.from = from;
        this.logLinks = logLinks;
    }

    public static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Creates a token (older unused tokens of the same purpose are revoked) and sends the link. */
    public void sendLink(User user, String purpose, Duration validity) {
        Instant now = Instant.now();
        for (PasswordResetToken old : tokenRepository.findAllByUser_IdAndPurposeAndUsedAtIsNull(user.getId(), purpose)) {
            old.usedAt = now;
            tokenRepository.save(old);
        }
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        PasswordResetToken t = new PasswordResetToken();
        t.user = user;
        t.purpose = purpose;
        t.tokenHash = hash(token);
        t.createdAt = now;
        t.expiresAt = now.plus(validity);
        tokenRepository.save(t);

        boolean reset = PasswordResetToken.RESET.equals(purpose);
        String link = frontendUrl + (reset ? "/reset-password?token=" : "/verify-email?token=") + token;
        String subject = reset ? "Reset your password" : "Verify your e-mail address";
        String text =
            (reset
                ? "Use this link to choose a new password. It expires in "
                : "Use this link to verify your e-mail address. It expires in ") +
            validity.toMinutes() +
            " minutes and can be used once:\n\n" +
            link +
            "\n\nIf you did not ask for this, ignore this message.";
        if (logLinks) LOG.warn("[DEV ONLY] {} link for {}: {}", reset ? "Password reset" : "E-mail verification", user.getEmail(), link);
        JavaMailSender sender = mailSender.getIfAvailable();
        if (sender == null) return;
        try {
            SimpleMailMessage m = new SimpleMailMessage();
            m.setFrom(from);
            m.setTo(user.getEmail());
            m.setSubject(subject);
            m.setText(text);
            sender.send(m);
        } catch (RuntimeException e) {
            LOG.warn("Could not send e-mail to {}: {}", user.getEmail(), e.getMessage());
        }
    }

    /** Returns the token if it is valid for the purpose, and marks it used. */
    public PasswordResetToken consume(String token, String purpose) {
        if (token == null || token.isBlank()) return null;
        PasswordResetToken t = tokenRepository.findByTokenHash(hash(token)).orElse(null);
        if (t == null || !purpose.equals(t.purpose) || t.usedAt != null || t.expiresAt.isBefore(Instant.now())) return null;
        t.usedAt = Instant.now();
        tokenRepository.save(t);
        return t;
    }
}
