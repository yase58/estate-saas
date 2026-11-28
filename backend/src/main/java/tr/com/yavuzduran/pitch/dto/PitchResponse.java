package tr.com.yavuzduran.pitch.dto;

import java.util.UUID;

/** Pitch text for one project, ready to copy or share. */
public record PitchResponse(UUID templateId, String text) {
}
