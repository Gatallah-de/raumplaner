package dev.raumplaner.auth;

import dev.raumplaner.common.error.ApiException;
import dev.raumplaner.user.Emails;
import dev.raumplaner.user.UserRepository;
import dev.raumplaner.user.UserResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import java.time.Duration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Register, log in, show the current user, hand out the CSRF token. Logout is handled by Spring Security. */
@RestController
@RequestMapping("/api/auth")
class AuthController {

    private final AuthService authService;
    private final LoginThrottle loginThrottle;
    private final UserRepository users;
    private final AuthenticationManager authenticationManager;
    private final SessionAuthenticationStrategy sessionAuthenticationStrategy;
    private final SecurityContextRepository securityContextRepository;
    private final SecurityContextHolderStrategy contextHolder = SecurityContextHolder.getContextHolderStrategy();

    AuthController(
            AuthService authService,
            LoginThrottle loginThrottle,
            UserRepository users,
            AuthenticationManager authenticationManager,
            SessionAuthenticationStrategy sessionAuthenticationStrategy,
            SecurityContextRepository securityContextRepository) {
        this.authService = authService;
        this.loginThrottle = loginThrottle;
        this.users = users;
        this.authenticationManager = authenticationManager;
        this.sessionAuthenticationStrategy = sessionAuthenticationStrategy;
        this.securityContextRepository = securityContextRepository;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    UserResponse register(@Valid @RequestBody RegisterRequest request) {
        return UserResponse.from(authService.register(request));
    }

    @PostMapping("/login")
    UserResponse login(
            @Valid @RequestBody LoginRequest request, HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        String email = Emails.normalize(request.email());
        // The real client address: behind the nginx proxy, Tomcat's RemoteIpValve takes it from
        // X-Real-IP, which nginx sets (see application.yml and deploy/nginx.conf).
        String ip = httpRequest.getRemoteAddr();
        loginThrottle.lockedFor(email, ip).ifPresent(remaining -> {
            // Same answer for a locked account and a locked IP, and for unknown accounts too.
            throw ApiException.tooManyRequests(
                    "LOGIN_LOCKED",
                    "Too many failed login attempts. Try again in " + minutes(remaining) + ".",
                    remaining);
        });

        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(email, request.password()));
        } catch (BadCredentialsException e) {
            loginThrottle.recordFailure(email, ip);
            throw e;
        }
        loginThrottle.recordSuccess(email);

        sessionAuthenticationStrategy.onAuthentication(authentication, httpRequest, httpResponse);
        SecurityContext context = contextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        contextHolder.setContext(context);
        securityContextRepository.saveContext(context, httpRequest, httpResponse);

        // The CSRF token was replaced on login; loading it writes the new XSRF-TOKEN cookie.
        if (httpRequest.getAttribute(CsrfToken.class.getName()) instanceof CsrfToken token) {
            token.getToken();
        }

        AuthUser user = (AuthUser) authentication.getPrincipal();
        return new UserResponse(user.id(), user.email(), user.displayName(), user.role());
    }

    @GetMapping("/me")
    UserResponse me(@AuthenticationPrincipal AuthUser user) {
        return users.findById(user.id()).map(UserResponse::from).orElseThrow(ApiException::unauthenticated);
    }

    @GetMapping("/csrf")
    CsrfResponse csrf(CsrfToken token) {
        return new CsrfResponse(token.getHeaderName(), token.getToken());
    }

    /** "15 minutes", "1 minute" (rounded up). */
    private static String minutes(Duration remaining) {
        long minutes = Math.max(1, (remaining.toSeconds() + 59) / 60);
        return minutes + (minutes == 1 ? " minute" : " minutes");
    }
}
