package tr.com.yavuzduran.pool.dto;

import java.util.UUID;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ContactRequestCreate(@NotNull SubjectKind subjectType, @NotNull UUID subjectId,
		@Size(max = 1000) String message) {

	public enum SubjectKind {
		LISTING, INQUIRY
	}

}
