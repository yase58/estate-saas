package tr.com.yavuzduran.interaction;

import java.time.Instant;

/**
 * A message from an imported chat (#13).
 *
 * @param audio    voice message file (WhatsApp {@code .opus}), or null
 * @param identity what the message is in the source file, independent of how it is shown (the same message read
 *                 from a .txt or a .zip, with or without transcription, has the same identity); the dedup key
 */
public record ExternalMessage(Instant occurredAt, String sender, String text, String audioFileName, byte[] audio,
		String identity) {
}
