package tr.com.yavuzduran.importing.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ContactPreviewRequest(@NotNull @Size(max = 5000) List<@Valid @NotNull ContactInput> contacts) {
}
