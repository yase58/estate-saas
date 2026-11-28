package tr.com.yavuzduran.voice;

import java.util.UUID;

import tr.com.yavuzduran.auth.CurrentUser;

/**
 * A feature whose records take spoken descriptions (projects, listings, inquiries). Implementations are Spring beans
 * of that feature; this package never touches their repositories.
 */
public interface VoiceSubject {

	SubjectType type();

	/** Throws {@code NotFoundException} unless the caller may see (and so describe) the record. */
	void checkAccess(CurrentUser user, UUID id);

	/**
	 * Like {@link #checkAccess} but locks the record's row until the transaction ends, so that a parallel delete
	 * (which must lock the same row and then call {@code SubjectVoiceNoteService.deleteFor}) cannot leave an orphaned
	 * note behind.
	 */
	void lockForWrite(CurrentUser user, UUID id);

	/**
	 * Appends a labelled block to the record's description, never changing existing text. Runs inside the record's
	 * tenant from a background job, without a user; does nothing if the record is gone.
	 */
	void appendToDescription(UUID id, String block);

}
