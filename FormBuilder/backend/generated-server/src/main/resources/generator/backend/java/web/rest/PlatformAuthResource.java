package __PKG__.web.rest;

import __PKG__.service.formplatform.AccountService;
import __PKG__.service.formplatform.AccountService.LoginRequest;
import __PKG__.service.formplatform.AccountService.LoginResult;
import __PKG__.service.formplatform.AccountService.Me;
import __PKG__.service.formplatform.AccountService.ProfileRequest;
import __PKG__.service.formplatform.AccountService.RegisterRequest;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** Authentication of the generated application: users, administrators and the Super Admin. */
@RestController
@RequestMapping("/api/auth")
public class PlatformAuthResource {

    public record TokenResponse(String token, Me user) {}

    public record PasswordChange(String currentPassword, String newPassword) {}

    public record EmailRequest(String email) {}

    public record ResetRequest(String token, String newPassword) {}

    public record TokenRequest(String token) {}

    private final AccountService accounts;
    private final AuthenticateController authenticateController;

    public PlatformAuthResource(AccountService accounts, AuthenticateController authenticateController) {
        this.accounts = accounts;
        this.authenticateController = authenticateController;
    }

    @PostMapping("/register")
    public ResponseEntity<Map<String, Object>> register(@RequestBody RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(accounts.register(request));
    }

    /** {"email", "password", "portal": "user" | "admin" | "super-admin"} */
    @PostMapping("/login")
    public TokenResponse login(@RequestBody LoginRequest request) {
        LoginResult r = accounts.login(request);
        return new TokenResponse(authenticateController.createToken(r.authentication(), false), r.user());
    }

    /** Tokens are stateless: the client discards its token; the logout is recorded in the audit log. */
    @PostMapping("/logout")
    public ResponseEntity<Void> logout() {
        accounts.logout();
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me")
    public Me me() {
        return accounts.me();
    }

    @PutMapping("/profile")
    public Me profile(@RequestBody ProfileRequest request) {
        return accounts.updateProfile(request);
    }

    @PostMapping("/change-password")
    public ResponseEntity<Void> changePassword(@RequestBody PasswordChange request) {
        accounts.changePassword(request.currentPassword(), request.newPassword());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<Void> forgotPassword(@RequestBody EmailRequest request) {
        accounts.forgotPassword(request.email());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/reset-password")
    public ResponseEntity<Void> resetPassword(@RequestBody ResetRequest request) {
        accounts.resetPassword(request.token(), request.newPassword());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/verify-email")
    public ResponseEntity<Void> verifyEmail(@RequestBody TokenRequest request) {
        accounts.verifyEmail(request.token());
        return ResponseEntity.noContent().build();
    }
}
