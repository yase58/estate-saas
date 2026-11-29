package tr.com.yavuzduran.audit;

/** What was done; the Turkish labels are in the frontend. */
public enum AuditAction {
	EXPORT, CUSTOMER_DELETED, CUSTOMERS_MERGED, CONTACTS_IMPORTED, CHAT_IMPORTED, CONTACT_SHARED, USER_CREATED,
	USER_CHANGED, PASSWORD_RESET, OFFICE_CHANGED
}
