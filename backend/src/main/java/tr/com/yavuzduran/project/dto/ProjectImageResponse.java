package tr.com.yavuzduran.project.dto;

import java.util.UUID;

import tr.com.yavuzduran.project.ProjectImage;

/** @param url relative to the API root, e.g. {@code /projects/{id}/images/{imageId}} */
public record ProjectImageResponse(UUID id, String url, String contentType, long size, int position) {

	public static ProjectImageResponse of(ProjectImage image) {
		return new ProjectImageResponse(image.getId(),
				"/projects/" + image.getProjectId() + "/images/" + image.getId(), image.getContentType(),
				image.getSize(), image.getPosition());
	}

}
