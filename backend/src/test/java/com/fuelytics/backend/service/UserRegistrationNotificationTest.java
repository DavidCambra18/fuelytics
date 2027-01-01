package com.fuelytics.backend.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.fuelytics.backend.dto.UserRegisterDTO;
import com.fuelytics.backend.dto.UserLoginDTO;
import com.fuelytics.backend.controller.UserController;
import com.fuelytics.backend.security.BrowserSession;
import com.fuelytics.backend.entity.User;
import com.fuelytics.backend.notification.MailNotification;
import com.fuelytics.backend.repository.UserRepository;
import com.fuelytics.backend.repository.VehicleRepository;
import com.fuelytics.backend.security.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

class UserRegistrationNotificationTest {
    private final UserRepository users = mock(UserRepository.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final BCryptPasswordEncoder encoder = mock(BCryptPasswordEncoder.class);
    private final UserService service = new UserService(users, mock(VehicleRepository.class), encoder,
            mock(JwtService.class), events);

    @Test
    void registrationRejectsDuplicateEmailAndOnlyWelcomesNewUsers() {
        var controller = new UserController(service, mock(BrowserSession.class));
        when(encoder.encode("Password-test")).thenReturn("hash");
        when(users.registerIfEmailAvailable("usuario", "new@example.com", "hash", null, null)).thenReturn(1, 0);
        var created = controller.register(registration());
        assertEquals(HttpStatus.CREATED, created.getStatusCode());
        var order = inOrder(users, events);
        order.verify(users).existsByUsername("usuario");
        order.verify(users).registerIfEmailAvailable("usuario", "new@example.com", "hash", null, null);
        order.verify(events).publishEvent(MailNotification.welcome("new@example.com", "usuario"));
        var duplicate = assertThrows(ResponseStatusException.class, () -> controller.register(registration()));
        assertEquals(HttpStatus.CONFLICT, duplicate.getStatusCode());
        assertEquals("El correo electrónico ya está registrado", duplicate.getReason());
        verify(encoder, times(2)).encode("Password-test");
        verifyNoMoreInteractions(events);
    }

    @Test
    void usernameConflictsDoNotDependOnEmail() {
        when(users.existsByUsername("usuario")).thenReturn(true);
        var error = assertThrows(ResponseStatusException.class, () -> service.register(registration()));
        assertEquals(HttpStatus.CONFLICT, error.getStatusCode());
        verify(users, never()).existsByEmail(anyString());
        verifyNoInteractions(events);
    }

    @Test
    void failedLoginsUseBcryptAndTheSameErrorForAllAccountTypes() {
        var login = new UserLoginDTO();
        login.setEmail("new@example.com");
        login.setPassword("Wrong-password");
        var local = new User();
        local.setPassword("stored-hash");
        when(users.findByEmail(login.getEmail())).thenReturn(null, new User(), local);
        for (int i = 0; i < 3; i++) {
            var failure = assertThrows(ResponseStatusException.class, () -> service.login(login));
            assertEquals(HttpStatus.UNAUTHORIZED, failure.getStatusCode());
            assertEquals("Correo o contraseña incorrectos", failure.getReason());
        }
        verify(encoder, times(2)).encode(login.getPassword());
        verify(encoder).matches(login.getPassword(), "stored-hash");
    }

    private UserRegisterDTO registration() {
        var dto = new UserRegisterDTO();
        dto.setUsername(" usuario ");
        dto.setEmail(" NEW@example.com ");
        dto.setPassword("Password-test");
        return dto;
    }

    @Test
    void availabilityUsesTheSameNormalizationAsRegistration() {
        service.emailExists(" NEW@example.com ");
        verify(users).existsByEmail("new@example.com");
        service.usernameExists(" usuario ");
        verify(users).existsByUsername("usuario");
    }
}
