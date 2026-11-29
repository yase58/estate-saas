package tr.com.yavuzduran.interaction;

import java.time.Instant;

/**
 * A message from an imported chat (#13).
 *
 * @param audio voice message file (WhatsApp {@code .opus}), or null
 */
public record ExternalMessage(Instant occurredAt, String sender, String text, String audioFileName, byte[] audio) {
}
