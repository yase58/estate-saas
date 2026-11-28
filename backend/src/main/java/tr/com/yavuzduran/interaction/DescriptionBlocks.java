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

	String block(InteractionSource source, Instant at, String text) {
		String label = switch (source) {
			case VOICE -> "Sesli not";
			case TEXT -> "Not";
			default -> throw new IllegalArgumentException("Not appended to the description: " + source);
		};
		return "[" + FORMAT.format(at.atZone(zone)) + ", " + label + "] " + text.strip();
	}

	static boolean appendsToDescription(InteractionSource source) {
		return source == InteractionSource.TEXT || source == InteractionSource.VOICE;
	}

}
