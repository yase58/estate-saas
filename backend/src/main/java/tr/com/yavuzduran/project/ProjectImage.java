package tr.com.yavuzduran.project;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import tr.com.yavuzduran.tenant.TenantEntity;

/** One picture of a project's gallery; the lowest position is the cover. */
@Entity
@Table(name = "project_images")
public class ProjectImage extends TenantEntity {

	@Column(name = "project_id", nullable = false, updatable = false)
	private UUID projectId;

	@Column(nullable = false)
	private String path;

	@Column(name = "content_type", nullable = false)
	private String contentType;

	@Column(nullable = false)
	private long size;

	@Column(nullable = false)
	private int position;

	protected ProjectImage() {
	}

	ProjectImage(UUID projectId, int position) {
		this.projectId = projectId;
		this.position = position;
	}

	void attach(String path, String contentType, long size) {
		this.path = path;
		this.contentType = contentType;
		this.size = size;
	}

	public UUID getProjectId() {
		return projectId;
	}

	public String getPath() {
		return path;
	}

	public String getContentType() {
		return contentType;
	}

	public long getSize() {
		return size;
	}

	public int getPosition() {
		return position;
	}

	void moveTo(int position) {
		this.position = position;
	}

}
