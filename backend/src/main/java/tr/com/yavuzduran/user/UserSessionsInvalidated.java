package tr.com.yavuzduran.user;

import java.util.UUID;

/**
 * Published (inside the transaction) when a user's password, role or active flag changes; the auth module
 * revokes the user's refresh tokens so other sessions end within one access-token lifetime.
 */
public record UserSessionsInvalidated(UUID userId) {
}
