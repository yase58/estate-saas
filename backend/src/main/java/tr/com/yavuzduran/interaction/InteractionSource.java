package tr.com.yavuzduran.interaction;

/** Where an entry of the interaction history came from. */
public enum InteractionSource {
	/** typed note */
	TEXT,
	/** voice memo transcript (#4) */
	VOICE,
	CALL,
	MEETING,
	/** imported WhatsApp message (#13) */
	WHATSAPP,
	/** other imports */
	IMPORT
}
