package tr.com.yavuzduran.listing;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;

import tr.com.yavuzduran.tenant.TenantEntity;

/** One picture of a listing; the lowest position is the cover. */
@Entity
@Table(name = "listing_images")
public class ListingImage extends TenantEntity {

	@Column(name = "listing_id", nullable = false, updatable = false)
	private UUID listingId;

	@Column(nullable = false)
	private String path;

	@Column(name = "content_type", nullable = false)
	private String contentType;

	@Column(nullable = false)
	private long size;

	@Column(nullable = false)
	private int position;

	protected ListingImage() {
	}

	ListingImage(UUID listingId, int position) {
		this.listingId = listingId;
		this.position = position;
	}

	void attach(String path, String contentType, long size) {
		this.path = path;
		this.contentType = contentType;
		this.size = size;
	}

	public UUID getListingId() {
		return listingId;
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
