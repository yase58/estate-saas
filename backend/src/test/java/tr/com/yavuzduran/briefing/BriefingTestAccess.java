package tr.com.yavuzduran.briefing;

import org.springframework.stereotype.Component;

/** Runs one office's morning (follow-ups and pushes) from tests without waiting for the schedule. */
@Component
public class BriefingTestAccess {

	private final BriefingService briefings;

	BriefingTestAccess(BriefingService briefings) {
		this.briefings = briefings;
	}

	public void run() {
		briefings.morningInCurrentOffice();
	}

}
