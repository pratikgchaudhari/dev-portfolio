package dev.portfolio;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * No published article has this slug (it may not exist, be a draft, or be scheduled for later).
 */
@ResponseStatus(HttpStatus.NOT_FOUND)
class PostNotFoundException extends RuntimeException {
    PostNotFoundException(String slug) {
        super("No published article: " + slug);
    }
}
