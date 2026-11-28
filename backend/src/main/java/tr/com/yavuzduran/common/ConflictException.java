package tr.com.yavuzduran.common;

/** A request that clashes with existing data (duplicate email, ...); maps to 409. */
public class ConflictException extends RuntimeException {

	public ConflictException(String message) {
		super(message);
	}

}
