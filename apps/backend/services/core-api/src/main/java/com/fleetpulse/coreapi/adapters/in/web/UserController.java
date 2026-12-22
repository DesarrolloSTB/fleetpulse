package com.fleetpulse.coreapi.adapters.in.web;

import com.fleetpulse.coreapi.adapters.in.web.api.AccountApi;
import com.fleetpulse.coreapi.adapters.in.web.api.model.AccountStatus;
import com.fleetpulse.coreapi.adapters.in.web.api.model.EmergencyContact;
import com.fleetpulse.coreapi.adapters.in.web.api.model.Me;
import com.fleetpulse.coreapi.adapters.in.web.api.model.PlanCode;
import com.fleetpulse.coreapi.adapters.in.web.api.model.Role;
import com.fleetpulse.coreapi.adapters.in.web.api.model.TemporaryPassword;
import com.fleetpulse.coreapi.adapters.in.web.api.model.User;
import com.fleetpulse.coreapi.adapters.in.web.api.model.UserInput;
import com.fleetpulse.coreapi.application.usecase.GetMeUseCase;
import com.fleetpulse.coreapi.application.usecase.ManageEmergencyContactUseCase;
import com.fleetpulse.coreapi.application.usecase.ManageUsersUseCase;
import com.fleetpulse.coreapi.application.usecase.SosRejectedException;
import com.fleetpulse.coreapi.application.usecase.UserManagementRejected;
import com.fleetpulse.coreapi.domain.user.ManagedUser;
import com.fleetpulse.coreapi.domain.user.UserProfile;
import java.security.Principal;
import java.util.List;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;

/** Users of the account (FTW-117): drivers and vehicle owners; the subscription answers 501. */
@RestController
class UserController implements AccountApi {

    private static final Logger log = LoggerFactory.getLogger(UserController.class);

    private final ManageUsersUseCase users;
    private final GetMeUseCase getMe;
    private final ManageEmergencyContactUseCase emergencyContacts;

    UserController(ManageUsersUseCase users, GetMeUseCase getMe,
                   ManageEmergencyContactUseCase emergencyContacts) {
        this.users = users;
        this.getMe = getMe;
        this.emergencyContacts = emergencyContacts;
    }

    @Override
    @PreAuthorize("hasAnyRole('ACCOUNT_ADMIN', 'VEHICLE_OWNER', 'DRIVER')")
    public ResponseEntity<Me> getMe() {
        UserProfile profile = getMe.execute(CurrentUser.subject())
                .orElseThrow(UserNotFoundException::new);
        return ResponseEntity.ok(new Me(
                profile.userId(),
                profile.name(),
                Role.fromValue(profile.role()),
                PlanCode.fromValue(profile.plan().name()),
                AccountStatus.fromValue(profile.accountStatus().name()),
                profile.canShareLinks()));
    }

    @Override
    @PreAuthorize("hasRole('ACCOUNT_ADMIN')")
    public ResponseEntity<User> createUser(UserInput userInput) {
        String admin = CurrentUser.subject();
        var created = users.create(admin, UserMapper.toNewUser(userInput));
        log.info("User created admin={} user={} role={}", admin, created.user().id(), created.user().role());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(UserMapper.toUser(created.user(), created.temporaryPassword()));
    }

    @Override
    @PreAuthorize("hasRole('ACCOUNT_ADMIN')")
    public ResponseEntity<List<User>> listUsers() {
        return ResponseEntity.ok(users.list(CurrentUser.subject()).stream()
                .map(user -> UserMapper.toUser(user, null))
                .toList());
    }

    @Override
    @PreAuthorize("hasRole('ACCOUNT_ADMIN')")
    public ResponseEntity<User> getUser(UUID userId) {
        return ResponseEntity.ok(UserMapper.toUser(users.get(CurrentUser.subject(), userId), null));
    }

    @Override
    @PreAuthorize("hasRole('ACCOUNT_ADMIN')")
    public ResponseEntity<User> updateUser(UUID userId, UserInput userInput) {
        String admin = CurrentUser.subject();
        ManagedUser updated = users.update(admin, userId, UserMapper.toNewUser(userInput));
        log.info("User updated admin={} user={} role={}", admin, userId, updated.role());
        return ResponseEntity.ok(UserMapper.toUser(updated, null));
    }

    @Override
    @PreAuthorize("hasRole('ACCOUNT_ADMIN')")
    public ResponseEntity<TemporaryPassword> resetUserPassword(UUID userId) {
        String admin = CurrentUser.subject();
        var result = users.resetPassword(admin, userId);
        log.info("Password reset admin={} user={} role={}", admin, userId, result.user().role());
        return ResponseEntity.ok(new TemporaryPassword(result.temporaryPassword()));
    }

    @Override
    @PreAuthorize("hasRole('ACCOUNT_ADMIN')")
    public ResponseEntity<Void> deleteUser(UUID userId) {
        String admin = CurrentUser.subject();
        ManagedUser deleted = users.delete(admin, userId);
        log.info("User deleted admin={} user={} role={}", admin, userId, deleted.role());
        return ResponseEntity.noContent().build();
    }

    @Override
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ACCOUNT_ADMIN')")
    public ResponseEntity<EmergencyContact> getEmergencyContact() {
        var contact = emergencyContacts.get(CurrentUser.subject());
        return ResponseEntity.ok(new EmergencyContact(contact.name(), contact.phone(), contact.email()));
    }

    @Override
    @org.springframework.security.access.prepost.PreAuthorize("hasRole('ACCOUNT_ADMIN')")
    public ResponseEntity<EmergencyContact> setEmergencyContact(EmergencyContact emergencyContact) {
        var saved = emergencyContacts.set(CurrentUser.subject(),
                new com.fleetpulse.coreapi.domain.sos.EmergencyContact(
                        emergencyContact.getName(), emergencyContact.getPhone(), emergencyContact.getEmail()));
        return ResponseEntity.ok(new EmergencyContact(saved.name(), saved.phone(), saved.email()));
    }

    @ExceptionHandler(SosRejectedException.class)
    ResponseEntity<ErrorResponse> sosRejected(SosRejectedException rejection) {
        return SosMapper.toErrorResponse(rejection);
    }

    @ExceptionHandler
    ResponseEntity<ErrorResponse> roleNotAllowed(UserMapper.RoleNotAllowed rejection) {
        return error(HttpStatus.BAD_REQUEST, "ROLE_NOT_ALLOWED",
                "Only ACCOUNT_ADMIN, DRIVER and VEHICLE_OWNER users can be created");
    }

    @ExceptionHandler
    ResponseEntity<ErrorResponse> rejected(UserManagementRejected rejection, Principal admin) {
        log.info("User operation rejected admin={} reason={}", admin.getName(), rejection.reason());
        String code = rejection.reason().name();
        return switch (rejection.reason()) {
            case NO_ACCOUNT -> error(HttpStatus.FORBIDDEN, code, "Your user has no account");
            case PLAN_NOT_ALLOWED -> error(HttpStatus.FORBIDDEN, code, "The Personal plan has no other users");
            case ENGINE_PERMISSION_NOT_ALLOWED -> error(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                    "Only a driver can get the engine stop permission");
            case PHONE_REQUIRED -> error(HttpStatus.BAD_REQUEST, code, "Phone is required for a driver");
            case ONE_VEHICLE_PER_DRIVER -> error(HttpStatus.BAD_REQUEST, code,
                    "A driver can have only one vehicle at a time");
            case UNKNOWN_VEHICLE -> error(HttpStatus.BAD_REQUEST, code, "A vehicle is not in this account");
            case USER_NOT_FOUND -> error(HttpStatus.NOT_FOUND, code, "User not found");
            case ROLE_NOT_ALLOWED -> error(HttpStatus.BAD_REQUEST, code, "The user role cannot change");
            case USER_IN_USE -> error(HttpStatus.CONFLICT, code, "User is referenced by account history");
            case EMAIL_TAKEN -> error(HttpStatus.CONFLICT, code, "The email is already used");
            case MAIN_ADMIN_PROTECTED -> error(HttpStatus.FORBIDDEN, code,
                    "Only the main admin can modify this user, and nobody can delete the main admin");
        };
    }

    @ExceptionHandler(UserNotFoundException.class)
    ResponseEntity<ErrorResponse> userNotFound() {
        return error(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User not found");
    }

    private static ResponseEntity<ErrorResponse> error(HttpStatus status, String code, String message) {
        return ResponseEntity.status(status).body(new ErrorResponse(code, message));
    }

    private static final class UserNotFoundException extends RuntimeException {
    }
}
