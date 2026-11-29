package dev.portfolio;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Records unique site visitors. Writes are protected by {@link ApiRequestGuard}.
 */
@RestController
public class VisitorController {
    private final VisitorService visitors;
    private final VisitorIdentity identity;

    public VisitorController(VisitorService visitors, VisitorIdentity identity) {
        this.visitors = visitors;
        this.identity = identity;
    }

    @PostMapping("/api/visitors")
    ResponseEntity<VisitorCount> record(HttpServletRequest request, HttpServletResponse response) {
        long total = visitors.record(identity.ensure(request, response));
        return ResponseEntity.ok()
                .cacheControl(CacheControl.noStore())
                .header("X-Robots-Tag", "noindex")
                .body(new VisitorCount(total));
    }

    record VisitorCount(long visitors) {}
}
