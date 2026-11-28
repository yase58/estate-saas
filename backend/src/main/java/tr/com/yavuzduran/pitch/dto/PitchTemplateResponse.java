package tr.com.yavuzduran.pitch.dto;

import java.util.UUID;

import tr.com.yavuzduran.pitch.PitchTemplate;

public record PitchTemplateResponse(UUID id, String name, String body) {

	public static PitchTemplateResponse of(PitchTemplate t) {
		return new PitchTemplateResponse(t.getId(), t.getName(), t.getBody());
	}

}
