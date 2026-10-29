package fit.se.smartdormitorymanagementsystemserver.security;

import org.springframework.security.core.AuthenticatedPrincipal;

/** Carries the database ID without changing the username used by existing services. */
public record AuthenticatedUserPrincipal(String userId, String username) implements AuthenticatedPrincipal {
    @Override
    public String getName() {
        return username;
    }
}
