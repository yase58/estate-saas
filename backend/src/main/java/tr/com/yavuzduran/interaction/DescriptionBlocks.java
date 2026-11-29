package tr.com.yavuzduran.interaction;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

import org.springframework.stereotype.Component;

import tr.com.yavuzduran.common.AppProperties;

/** Labelled blocks appended to a customer's description: {@code [28.11.2026 14:05, Sesli not] text}. */
@Component
class DescriptionBlocks {

	private static final DateTimeFormatter FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

	private final ZoneId zone;

	DescriptionBlocks(AppProperties properties) {
		this.zone = properties.timezone();
	}

	ZoneId zone() {
		return zone;
	}

	String block(InteractionSource source, Instant at, String text) {
		return block(label(source), at, text);
	}

	/** A correction is appended as a new block; the earlier block stays (never rewrite, CLAUDE.md rule 5). */
	String correctionBlock(InteractionSource source, Instant at, String text) {
		return block(label(source) + " düzeltildi", at, text);
	}

	String block(String label, Instant at, String text) {
		return "[" + FORMAT.format(at.atZone(zone)) + ", " + label + "] " + text.strip();
	}

	private static String label(InteractionSource source) {
		return switch (source) {
			case VOICE -> "Sesli not";
			case TEXT -> "Not";
			default -> throw new IllegalArgumentException("Not appended to the description: " + source);
		};
	}

	static boolean appendsToDescription(InteractionSource source) {
		return source == InteractionSource.TEXT || source == InteractionSource.VOICE;
	}

}
