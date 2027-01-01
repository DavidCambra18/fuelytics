package com.fuelytics.backend.controller;

import java.util.Map;
import com.fuelytics.backend.security.BrowserSession;
import jakarta.servlet.http.HttpServletRequest;
import com.fuelytics.backend.dto.PublicUserProfileDTO;
import java.security.Principal;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import com.fuelytics.backend.dto.UserPrivacyDTO;
import com.fuelytics.backend.dto.UserLoginDTO;
import com.fuelytics.backend.dto.UserProfileDTO;
import com.fuelytics.backend.dto.UserRegisterDTO;
import com.fuelytics.backend.dto.DeleteAccountDTO;
import com.fuelytics.backend.service.UserService;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;

    private final BrowserSession sessions;

    public UserController(UserService userService, BrowserSession sessions) {
        this.sessions = sessions;
        this.userService = userService;
    }

    @GetMapping("/session")
    public ResponseEntity<?> session(HttpServletRequest request) {
        Object identity = request.getAttribute(BrowserSession.ATTRIBUTE);
        return ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.noStore())
                .body(identity == null ? Map.of() : identity);
    }

    @DeleteMapping("/session")
    public ResponseEntity<Void> logout(HttpServletRequest request) {
        if (!sessions.accepts(request)) return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        return ResponseEntity.noContent().header("Set-Cookie", sessions.logout(request).toString()).build();
    }

    @PostMapping("/register")
    public ResponseEntity<Map<String, String>> register(@Valid @RequestBody UserRegisterDTO dto) {
        userService.register(dto);
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of("message", "Usuario registrado correctamente"));
    }

    @PostMapping("/login")
    public ResponseEntity<Map<String, String>> login(@Valid @RequestBody UserLoginDTO dto) {
        return ResponseEntity.ok(userService.login(dto));
    }

    @GetMapping("/profile")
    public UserProfileDTO getProfile(Principal principal) {
        return userService.getProfile(principal.getName());
    }

    @DeleteMapping("/account")
    public ResponseEntity<Void> deleteAccount(Principal principal, @Valid @RequestBody DeleteAccountDTO request) {
        userService.deleteAccount(principal.getName(), request.password());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/public/{username}")
    public ResponseEntity<PublicUserProfileDTO> getPublicProfile(@PathVariable String username, Principal principal) {
        String currentEmail = principal != null ? principal.getName() : null;
        return ResponseEntity.ok(userService.getPublicProfile(username, currentEmail));
    }

    @PutMapping("/profile")
    public UserProfileDTO updateProfile(Principal principal, @Valid @RequestBody UserProfileDTO dto) {
        return userService.updateProfile(principal.getName(), dto);
    }

    @PutMapping("/privacy")
    public UserProfileDTO updatePrivacy(Principal principal, @Valid @RequestBody UserPrivacyDTO dto) {
        return userService.updatePrivacy(principal.getName(), dto);
    }

    public record EmailCheck(@NotBlank @Email @Size(max = 254) String email) {
        public EmailCheck {
            if (email != null) email = email.trim();
        }
    }

    @PostMapping("/check-email")
    public ResponseEntity<Void> checkEmail(@Valid @RequestBody EmailCheck request) {
        var status = userService.emailExists(request.email()) ? HttpStatus.CONFLICT : HttpStatus.OK;
        return ResponseEntity.status(status).cacheControl(org.springframework.http.CacheControl.noStore()).build();
    }

    @GetMapping("/check-username")
    public ResponseEntity<Void> checkUsername(@RequestParam String username) {
        if (userService.usernameExists(username)) {
            return ResponseEntity.status(HttpStatus.CONFLICT).build();
        }
        return ResponseEntity.ok().build();
    }

}
