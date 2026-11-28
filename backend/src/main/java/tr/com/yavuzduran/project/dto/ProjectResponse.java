package tr.com.yavuzduran.project.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;

import tr.com.yavuzduran.project.Project;
import tr.com.yavuzduran.project.ProjectCategory;

/** A project with its gallery in display order (first image is the cover). */
public record ProjectResponse(UUID id, String name, ProjectCategory category,
		@Schema(nullable = true) String location, List<String> roomTypes,
		@Schema(nullable = true) BigDecimal priceMin, @Schema(nullable = true) BigDecimal priceMax,
		@Schema(nullable = true) String paymentPlan, @Schema(nullable = true) LocalDate deliveryDate,
		@Schema(nullable = true) String highlights, String description, List<ProjectImageResponse> images,
		Instant createdAt, Instant updatedAt) {

	public static ProjectResponse of(Project p, List<ProjectImageResponse> images) {
		return new ProjectResponse(p.getId(), p.getName(), p.getCategory(), p.getLocation(), p.getRoomTypes(),
				p.getPriceMin(), p.getPriceMax(), p.getPaymentPlan(), p.getDeliveryDate(), p.getHighlights(),
				p.getDescription(), images, p.getCreatedAt(), p.getUpdatedAt());
	}

}
