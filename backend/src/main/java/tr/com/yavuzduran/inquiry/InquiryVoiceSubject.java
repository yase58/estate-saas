package tr.com.yavuzduran.inquiry;

import java.util.UUID;

import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.voice.SubjectType;
import tr.com.yavuzduran.voice.VoiceSubject;

/** Spoken inquiry descriptions: whoever sees the inquiry (its agent, the office admin) may record them. */
@Component
class InquiryVoiceSubject implements VoiceSubject {

	private final InquiryService inquiries;

	InquiryVoiceSubject(@Lazy InquiryService inquiries) {
		this.inquiries = inquiries;
	}

	@Override
	public SubjectType type() {
		return SubjectType.INQUIRY;
	}

	@Override
	public void checkAccess(CurrentUser user, UUID id) {
		inquiries.get(user, id);
	}

	@Override
	public void lockForWrite(CurrentUser user, UUID id) {
		inquiries.lockVisible(user, id);
	}

	@Override
	public void appendToDescription(UUID id, String block) {
		inquiries.appendBlock(id, block);
	}

}
