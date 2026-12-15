package com.resolveit.resolveit_backend;

import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    record RegisterRequest(String name, String email, String password) {}
    record LoginRequest(String email, String password) {}
    record UserView(Long id, String name, String email, String role, String department) {}
    record AuthResponse(String token, UserView user) {}

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final TokenService tokens;

    public AuthController(UserRepository users, PasswordEncoder encoder, TokenService tokens) {
        this.users = users;
        this.encoder = encoder;
        this.tokens = tokens;
    }

    private UserView view(User u) {
        return new UserView(u.id, u.name, u.email, u.role, u.department);
    }

    private ResponseEntity<?> error(HttpStatus status, String message) {
        return ResponseEntity.status(status).body(Map.of("error", message));
    }

    @PostMapping("/register")
    public ResponseEntity<?> register(@RequestBody RegisterRequest req) {
        if (req.name() == null || req.name().isBlank()
                || req.email() == null || !req.email().contains("@")
                || req.password() == null || req.password().length() < 4) {
            return error(HttpStatus.BAD_REQUEST, "invalid_details");
        }

        String email = req.email().trim().toLowerCase();
        if (users.findByEmail(email).isPresent()) {
            return error(HttpStatus.CONFLICT, "email_exists");
        }

        // Anyone who registers is a citizen. Officers and admins are created by an admin.
        User u = new User();
        u.name = req.name().trim();
        u.email = email;
        u.password = encoder.encode(req.password());
        u.role = "citizen";
        users.save(u);

        return ResponseEntity.ok(new AuthResponse(tokens.issue(u), view(u)));
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginRequest req) {
        if (req.email() == null || req.password() == null) {
            return error(HttpStatus.BAD_REQUEST, "invalid_details");
        }

        User u = users.findByEmail(req.email().trim().toLowerCase()).orElse(null);
        if (u == null || !encoder.matches(req.password(), u.password)) {
            return error(HttpStatus.UNAUTHORIZED, "wrong_credentials");
        }

        return ResponseEntity.ok(new AuthResponse(tokens.issue(u), view(u)));
    }

    @GetMapping("/me")
    public ResponseEntity<?> me(Authentication auth) {
        return users.findByEmail(auth.getName())
                .<ResponseEntity<?>>map(u -> ResponseEntity.ok(view(u)))
                .orElseGet(() -> error(HttpStatus.UNAUTHORIZED, "unknown_user"));
    }
}