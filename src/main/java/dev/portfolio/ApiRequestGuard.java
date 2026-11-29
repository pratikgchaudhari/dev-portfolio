package dev.portfolio;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Set;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * Rejects cross-site writes to {@code /api/**}. Browsers cannot add the custom {@code X-Portfolio-Request} header to
 * cross-origin form posts, and CORS is not enabled, so requiring it blocks CSRF-style requests.
 */
@Configuration
class ApiRequestGuard implements HandlerInterceptor, WebMvcConfigurer {
    static final String HEADER = "X-Portfolio-Request";
    private static final Set<String> SAFE_METHODS = Set.of("GET", "HEAD", "OPTIONS");

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this).addPathPatterns("/api/**");
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {
        if (SAFE_METHODS.contains(request.getMethod())) return true;
        if ("1".equals(request.getHeader(HEADER)) && !"cross-site".equals(request.getHeader("Sec-Fetch-Site"))) {
            return true;
        }
        response.sendError(HttpStatus.FORBIDDEN.value());
        return false;
    }
}
