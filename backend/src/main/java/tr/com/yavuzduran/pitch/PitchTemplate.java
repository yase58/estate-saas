package tr.com.yavuzduran.pitch;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import tr.com.yavuzduran.tenant.TenantEntity;

/** An office's pitch text with {placeholders} filled from a project (#8). */
@Entity
@Table(name = "pitch_templates")
public class PitchTemplate extends TenantEntity {

	@Column(nullable = false)
	private String name;

	@Column(nullable = false)
	private String body;

	protected PitchTemplate() {
	}

	PitchTemplate(String name, String body) {
		this.name = name;
		this.body = body;
	}

	public String getName() {
		return name;
	}

	public String getBody() {
		return body;
	}

	void update(String name, String body) {
		this.name = name;
		this.body = body;
	}

}
