package __PKG__.web.rest;

import __PKG__.service.formplatform.AdminService;
import __PKG__.service.formplatform.AdminService.AdminRequest;
import __PKG__.service.formplatform.AdminService.AdminView;
import __PKG__.service.formplatform.AdminService.FormPermission;
import __PKG__.service.formplatform.UserAdminService;
import __PKG__.service.formplatform.UserAdminService.UserUpdate;
import __PKG__.service.formplatform.UserAdminService.UserView;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** User management (administrators within their permissions) and administrator management (Super Admin). */
@RestController
@RequestMapping("/api")
public class PlatformUsersResource {

    private final UserAdminService users;
    private final AdminService admins;

    public PlatformUsersResource(UserAdminService users, AdminService admins) {
        this.users = users;
        this.admins = admins;
    }

    @GetMapping("/users")
    public ResponseEntity<List<UserView>> users(
        @RequestParam(required = false) String q,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "20") int size
    ) {
        Page<UserView> p = users.list(q, page, size);
        return ResponseEntity.ok().header("X-Total-Count", String.valueOf(p.getTotalElements())).body(p.getContent());
    }

    @GetMapping("/users/{id}")
    public UserView user(@PathVariable Long id) {
        return users.get(id);
    }

    @PutMapping("/users/{id}")
    public UserView updateUser(@PathVariable Long id, @RequestBody UserUpdate body) {
        return users.update(id, body);
    }

    @DeleteMapping("/users/{id}")
    public ResponseEntity<Void> deleteUser(@PathVariable Long id) {
        users.delete(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/admins")
    public List<AdminView> admins() {
        return admins.list();
    }

    @GetMapping("/admins/default-permissions")
    public List<FormPermission> defaultPermissions() {
        return admins.defaultPermissions();
    }

    @GetMapping("/admins/{id}")
    public AdminView admin(@PathVariable Long id) {
        return admins.get(id);
    }

    @PostMapping("/admins")
    public ResponseEntity<AdminView> createAdmin(@RequestBody AdminRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(admins.create(body));
    }

    @PutMapping("/admins/{id}")
    public AdminView updateAdmin(@PathVariable Long id, @RequestBody AdminRequest body) {
        return admins.update(id, body);
    }

    @DeleteMapping("/admins/{id}")
    public ResponseEntity<Void> deleteAdmin(@PathVariable Long id) {
        admins.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/admins/{id}/reset-password")
    public ResponseEntity<Void> resetAdminPassword(@PathVariable Long id) {
        admins.sendPasswordReset(id);
        return ResponseEntity.noContent().build();
    }
}
