package tr.com.yavuzduran.common;

import java.security.SecureRandom;
import java.util.UUID;

/** Generates time-ordered UUIDv7 identifiers (RFC 9562), so primary-key indexes stay compact. */
public final class Ids {

	private static final SecureRandom RANDOM = new SecureRandom();

	private Ids() {
	}

	public static UUID newId() {
		long millis = System.currentTimeMillis();
		long randA = RANDOM.nextLong() & 0x0FFFL;
		long msb = (millis << 16) | 0x7000L | randA;
		long lsb = (RANDOM.nextLong() & 0x3FFFFFFFFFFFFFFFL) | 0x8000000000000000L;
		return new UUID(msb, lsb);
	}

}
