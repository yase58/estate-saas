package tr.com.yavuzduran.common;

/** The caller is known but their role does not allow the action (403); the message is shown to the user. */
public class ForbiddenException extends RuntimeException {

	public ForbiddenException(String message) {
		super(message);
	}

}
