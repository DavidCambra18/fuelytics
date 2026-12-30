package com.fuelytics.backend.service;

import java.util.HashSet;
import java.util.Map;
import java.util.Locale;
import java.util.Comparator;

import org.springframework.http.HttpStatus;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.fuelytics.backend.dto.UserPrivacyDTO;
import com.fuelytics.backend.dto.UserLoginDTO;
import com.fuelytics.backend.dto.UserProfileDTO;
import com.fuelytics.backend.dto.UserRegisterDTO;
import com.fuelytics.backend.dto.PublicUserProfileDTO;
import com.fuelytics.backend.entity.User;
import com.fuelytics.backend.repository.UserRepository;
import com.fuelytics.backend.repository.VehicleRepository;
import com.fuelytics.backend.security.JwtService;
import com.fuelytics.backend.validation.ReservedUsernames;
import com.fuelytics.backend.notification.MailNotification;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final VehicleRepository vehicleRepository;
    private final BCryptPasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final ApplicationEventPublisher events;

    public UserService(UserRepository userRepository,
            VehicleRepository vehicleRepository,
            BCryptPasswordEncoder passwordEncoder,
            JwtService jwtService, ApplicationEventPublisher events) {
        this.userRepository = userRepository;
        this.vehicleRepository = vehicleRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.events = events;
    }

    @Transactional
    public Map<String, String> register(UserRegisterDTO dto) {

        String email = dto.getEmail().trim().toLowerCase(Locale.ROOT);
        String username = dto.getUsername().trim();
        ReservedUsernames.requireAllowed(username);

        if (userRepository.existsByEmail(email)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "El correo electrónico ya está registrado");
        }

        if (userRepository.existsByUsername(username)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "El nombre de usuario ya está en uso");
        }

        User user = new User();
        user.setUsername(username);
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(dto.getPassword()));
        user.setFirstName(normalize(dto.getFirstName()));
        user.setLastName(normalize(dto.getLastName()));
        user.setProfilePublic(false);

        userRepository.save(user);

        events.publishEvent(MailNotification.welcome(user.getEmail(), user.getUsername()));

        return Map.of("message", "Usuario registrado correctamente");
    }

    public UserProfileDTO getProfile(String email) {
        User user = findUserByEmail(email);
        return toProfileDTO(user);
    }

    @Transactional
    public void deleteAccount(String email, String password) {
        User user = userRepository.findByEmailForUpdate(email);
        if (user == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado");
        }
        if (password == null || password.isBlank() || user.getPassword() == null || !passwordEncoder.matches(password, user.getPassword())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "La contraseña no es correcta");
        }
        // PostgreSQL removes dependent data through the schema's ON DELETE CASCADE constraints.
        userRepository.delete(user);
        userRepository.flush();
    }

    public PublicUserProfileDTO getPublicProfile(String username, String currentEmail) {
        User user = userRepository.findByUsername(username);

        if (user == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado");
        }

        boolean isOwner = currentEmail != null && currentEmail.equals(user.getEmail());

        if (!Boolean.TRUE.equals(user.getProfilePublic()) && !isOwner) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Este perfil es privado");
        }

        var vehicles = vehicleRepository.findByUserId(user.getId()).stream()
                .filter(vehicle -> Boolean.TRUE.equals(vehicle.getIsPublic()))
                .map(v -> new PublicUserProfileDTO.VehicleSummary(v.getId(), v.getBrand(), v.getModel(), v.getYear(), true))
                .toList();
        return new PublicUserProfileDTO(user.getUsername(), vehicles);
    }

    @Transactional
    public UserProfileDTO updateProfile(String email, UserProfileDTO dto) {
        User user = userRepository.findByEmailForUpdate(email);
        if (user == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado");
        String nextUsername = normalize(dto.getUsername());
        if (nextUsername != null && !nextUsername.equals(user.getUsername())) ReservedUsernames.requireAllowed(nextUsername);

        if (nextUsername != null && !nextUsername.equals(user.getUsername())
                && userRepository.existsByUsernameAndIdNot(nextUsername, user.getId())) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Usuario ya en uso");
        }

        if (nextUsername != null) {
            user.setUsername(nextUsername);
        }

        user.setFirstName(normalize(dto.getFirstName()));
        user.setLastName(normalize(dto.getLastName()));

        userRepository.save(user);

        return toProfileDTO(user);
    }

    @Transactional
    public UserProfileDTO updatePrivacy(String email, UserPrivacyDTO dto) {
        User user = userRepository.findByEmailForUpdate(email);
        if (user == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado");

        // Lock in a consistent order. Any missing or unowned vehicle rolls back the entire change.
        if (dto.getVehicles() != null) {
            var seen = new HashSet<Integer>();
            for (var item : dto.getVehicles().stream().sorted(Comparator.comparing(UserPrivacyDTO.VehiclePrivacy::id)).toList()) {
                if (!seen.add(item.id())) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Vehículo duplicado");
                var vehicle = vehicleRepository.findByIdForUpdate(item.id())
                        .filter(v -> user.getId().equals(v.getUser().getId()))
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Vehículo no disponible"));
                vehicle.setIsPublic(item.isPublic());
                vehicle.setShowFuelData(item.isPublic() && item.showFuelData());
                vehicle.setShowStationBrand(item.isPublic() && item.showFuelData()
                        && Boolean.TRUE.equals(item.showStationBrand()));
                vehicle.setShowExpenses(item.isPublic() && item.showExpenses());
                vehicle.setShowStatistics(item.isPublic() && item.showStatistics());
            }
        }
        if (dto.getProfilePublic() != null) {
            user.setProfilePublic(dto.getProfilePublic());
        }

        userRepository.save(user);

        return toProfileDTO(user);
    }

    private User findUserByEmail(String email) {
        User user = userRepository.findByEmail(email);

        if (user == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Usuario no encontrado");
        }

        return user;
    }

    private UserProfileDTO toProfileDTO(User user) {
        UserProfileDTO dto = new UserProfileDTO();
        dto.setUsername(user.getUsername());
        dto.setFirstName(user.getFirstName());
        dto.setLastName(user.getLastName());
        dto.setProfilePublic(user.getProfilePublic());
        return dto;
    }

    private String normalize(String value) {
        if (value == null) {
            return null;
        }

        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    public Map<String, String> login(UserLoginDTO dto) {

        User user = userRepository.findByEmail(dto.getEmail().trim().toLowerCase(Locale.ROOT));

        if (user == null || user.getPassword() == null || !passwordEncoder.matches(dto.getPassword(), user.getPassword())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Correo o contraseña incorrectos");
        }

        String token = jwtService.generateToken(user.getEmail(), user.getId());

        return Map.of(
                "token", token,
                "username", user.getUsername(),
                "email", user.getEmail());
    }

    public boolean usernameExists(String username) {
        ReservedUsernames.requireAllowed(username);
        return userRepository.existsByUsername(username.trim());
    }

    public boolean emailExists(String email) {
        return userRepository.existsByEmail(email.trim().toLowerCase(Locale.ROOT));
    }
}
