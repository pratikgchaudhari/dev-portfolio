package dev.portfolio;

import org.springframework.stereotype.Component;

/**
 * Anonymous article-reader cookie used for article likes, views, and shares.
 */
@Component
public class ReaderIdentity extends AnonymousIdCookie {
    static final String COOKIE = "portfolio_reader";

    public ReaderIdentity() {
        super(COOKIE);
    }
}
