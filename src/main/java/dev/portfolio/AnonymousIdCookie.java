package dev.portfolio;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;

/**
 * A random, anonymous browser id stored in an HttpOnly, SameSite=Lax cookie for up to a year.
 */
abstract class AnonymousIdCookie {
    private static final Duration LIFETIME = Duration.ofDays(365);
    private final String cookieName;

    AnonymousIdCookie(String cookieName) {
        this.cookieName = cookieName;
    }

    /**
     * The browser's id, or {@code null} when the cookie is missing or not a canonical UUID.
     */
    public UUID find(HttpServletRequest request) {
        if (request.getCookies() == null) return null;
        for (var cookie : request.getCookies()) {
            if (cookieName.equals(cookie.getName())) {
                try {
                    var id = UUID.fromString(cookie.getValue());
                    if (id.toString().equalsIgnoreCase(cookie.getValue())) return id;
                } catch (IllegalArgumentException ignored) {
                    return null;
                }
            }
        }
        return null;
    }

    /**
     * Returns the browser's id, issuing a new one if needed, and refreshes the cookie's lifetime.
     */
    public UUID ensure(HttpServletRequest request, HttpServletResponse response) {
        UUID id = find(request);
        if (id == null) id = UUID.randomUUID();
        response.addHeader(
                HttpHeaders.SET_COOKIE,
                ResponseCookie.from(cookieName, id.toString())
                        .httpOnly(true)
                        .secure(request.isSecure())
                        .sameSite("Lax")
                        .path("/")
                        .maxAge(LIFETIME)
                        .build()
                        .toString());
        return id;
    }
}
