package com.formbuilder.web.rest;

import com.formbuilder.domain.User;
import com.formbuilder.repository.UserRepository;
import com.formbuilder.security.SecurityUtils;
import com.formbuilder.service.UserService;
import com.formbuilder.service.dto.AdminUserDTO;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.authentication.builders.AuthenticationManagerBuilder;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/auth")
public class FormBuilderAuthResource {

    private final AuthenticationManagerBuilder authenticationManagerBuilder;
    private final AuthenticateController authenticateController;
    private final UserRepository userRepository;
    private final UserService userService;

    public FormBuilderAuthResource(
        AuthenticationManagerBuilder authenticationManagerBuilder,
        AuthenticateController authenticateController,
        UserRepository userRepository,
        UserService userService
    ) {
        this.authenticationManagerBuilder = authenticationManagerBuilder;
        this.authenticateController = authenticateController;
        this.userRepository = userRepository;
        this.userService = userService;
    }

    @PostMapping("/signup")
    public ResponseEntity<AuthResponse> signup(@Valid @RequestBody SignupRequest request) {
        String email = request.email().toLowerCase(Locale.ROOT);
        AdminUserDTO userDTO = new AdminUserDTO();
        userDTO.setLogin(loginForEmail(email));
        userDTO.setEmail(email);
        userDTO.setFirstName(request.firstName());
        userDTO.setLastName(request.lastName());
        userDTO.setLangKey("en");

        User user = userService.registerUser(userDTO, request.password());
        user.setActivated(true);
        user.setActivationKey(null);
        userRepository.saveAndFlush(user);

        return ResponseEntity.ok(authenticate(email, request.password()));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return ResponseEntity.ok(authenticate(request.email().toLowerCase(Locale.ROOT), request.password()));
    }

    @GetMapping("/me")
    public UserResponse me() {
        String login = SecurityUtils.getCurrentUserLogin().orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        User user = userRepository.findOneByLogin(login).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return toUserResponse(user);
    }

    private AuthResponse authenticate(String email, String password) {
        Authentication authentication = authenticationManagerBuilder
            .getObject()
            .authenticate(new UsernamePasswordAuthenticationToken(email, password));
        User user = userRepository.findOneByEmailIgnoreCase(email).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        return new AuthResponse(authenticateController.createToken(authentication, false), toUserResponse(user));
    }

    private String loginForEmail(String email) {
        if (email.length() <= 50) {
            return email;
        }
        return "u" + UUID.nameUUIDFromBytes(email.getBytes(StandardCharsets.UTF_8)).toString().replace("-", "");
    }

    private UserResponse toUserResponse(User user) {
        return new UserResponse(user.getId(), user.getFirstName(), user.getLastName(), user.getEmail());
    }

    public record SignupRequest(
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(max = 50) String firstName,
        @NotBlank @Size(max = 50) String lastName,
        @NotBlank @Size(min = 4, max = 100) String password
    ) {}

    public record LoginRequest(@NotBlank @Email @Size(max = 254) String email, @NotBlank String password) {}

    public record UserResponse(Long id, String firstName, String lastName, String email) {}

    public record AuthResponse(String token, UserResponse user) {}
}
