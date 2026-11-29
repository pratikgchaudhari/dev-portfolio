package dev.portfolio;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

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
        // Same guard as article engagement: a custom header blocks cross-origin form posts; CORS is not enabled.
        if (!"1".equals(request.getHeader("X-Portfolio-Request"))
                || "cross-site".equals(request.getHeader("Sec-Fetch-Site"))) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN);
        }
        long total = visitors.record(identity.ensure(request, response));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .header("X-Robots-Tag", "noindex").body(new VisitorCount(total));
    }

    record VisitorCount(long visitors) {
    }
}
