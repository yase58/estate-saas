package tr.com.yavuzduran.common;

/** Who outside the office sees a listing or inquiry (#16). */
public enum Visibility {

	/** Only this office. */
	PRIVATE,

	/** The shared pool, without the office and agent: others ask for contact first. */
	POOL_MASKED,

	/** The shared pool, with the office and agent. */
	POOL_OPEN;

	public boolean pooled() {
		return this != PRIVATE;
	}

}
