package tr.com.yavuzduran.voice;

/** What a spoken description belongs to; also the URL segment of its endpoints. */
public enum SubjectType {

	PROJECT("projects"), LISTING("listings"), INQUIRY("inquiries");

	private final String path;

	SubjectType(String path) {
		this.path = path;
	}

	public String path() {
		return path;
	}

	public static SubjectType fromPath(String path) {
		for (SubjectType type : values()) {
			if (type.path.equals(path)) {
				return type;
			}
		}
		throw new IllegalArgumentException(path);
	}

}
