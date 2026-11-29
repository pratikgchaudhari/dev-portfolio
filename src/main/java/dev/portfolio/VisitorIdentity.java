package dev.portfolio;

import org.springframework.stereotype.Component;

/**
 * Anonymous site-visitor cookie, kept separate from the article reader cookie.
 */
@Component
public class VisitorIdentity extends AnonymousIdCookie {
    static final String COOKIE = "portfolio_visitor";

    public VisitorIdentity() {
        super(COOKIE);
    }
}
