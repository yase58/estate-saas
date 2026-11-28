package tr.com.yavuzduran.common;

/** Thrown when a resource does not exist <em>or</em> the caller may not see it; both map to 404. */
public class NotFoundException extends RuntimeException {

	public NotFoundException(String message) {
		super(message);
	}

}
