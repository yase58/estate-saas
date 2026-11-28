package tr.com.yavuzduran.location.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Display names of a location triple, e.g. "Çankaya, Ankara". */
public record LocationNamesResponse(@Schema(nullable = true) String province, @Schema(nullable = true) String district,
		@Schema(nullable = true) String neighbourhood) {
}
