package tr.com.yavuzduran.common;

/** A request that is well-formed but not acceptable (business rule); maps to 400 with the message shown to users. */
public class BadRequestException extends RuntimeException {

	public BadRequestException(String message) {
		super(message);
	}

	public BadRequestException(String message, Throwable cause) {
		super(message, cause);
	}

}
