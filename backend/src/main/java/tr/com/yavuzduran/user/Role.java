package tr.com.yavuzduran.user;

public enum Role {

	/** Platform operator; manages offices (Phase 4). */
	SUPER_ADMIN,

	/** Office manager: sees all customers of the office and manages its agents. */
	TENANT_ADMIN,

	/** Field agent: sees only customers assigned to them. */
	AGENT

}
