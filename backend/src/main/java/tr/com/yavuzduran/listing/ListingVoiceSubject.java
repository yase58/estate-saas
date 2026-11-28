package tr.com.yavuzduran.listing;

import java.util.UUID;

import org.springframework.stereotype.Component;

import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.voice.SubjectType;
import tr.com.yavuzduran.voice.VoiceSubject;

/** Spoken listing descriptions: everyone in the office hears them; the listing's editors record them. */
@Component
class ListingVoiceSubject implements VoiceSubject {

	private final ListingService listings;

	ListingVoiceSubject(@org.springframework.context.annotation.Lazy ListingService listings) {
		this.listings = listings;
	}

	@Override
	public SubjectType type() {
		return SubjectType.LISTING;
	}

	@Override
	public void checkAccess(CurrentUser user, UUID id) {
		listings.get(id);
	}

	@Override
	public void lockForWrite(CurrentUser user, UUID id) {
		listings.lockEditable(user, id);
	}

	@Override
	public void appendToDescription(UUID id, String block) {
		listings.appendBlock(id, block);
	}

}
