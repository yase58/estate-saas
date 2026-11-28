package tr.com.yavuzduran.storage;

import java.util.Arrays;
import java.util.Optional;

/**
 * Image types the app stores, recognised by their leading bytes. The type a client claims is never trusted: files
 * are served with the detected type (and {@code nosniff}), so an upload cannot pose as HTML or script.
 */
public enum ImageFormat {

	JPEG("image/jpeg", "jpg"), PNG("image/png", "png"), WEBP("image/webp", "webp");

	/** Bytes needed by {@link #detect}. */
	public static final int HEADER_LENGTH = 12;

	private final String contentType;

	private final String extension;

	ImageFormat(String contentType, String extension) {
		this.contentType = contentType;
		this.extension = extension;
	}

	public String contentType() {
		return contentType;
	}

	public String extension() {
		return extension;
	}

	public static Optional<ImageFormat> detect(byte[] header) {
		if (startsWith(header, 0, 0xFF, 0xD8, 0xFF)) {
			return Optional.of(JPEG);
		}
		if (startsWith(header, 0, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A)) {
			return Optional.of(PNG);
		}
		if (startsWith(header, 0, 'R', 'I', 'F', 'F') && startsWith(header, 8, 'W', 'E', 'B', 'P')) {
			return Optional.of(WEBP);
		}
		return Optional.empty();
	}

	private static boolean startsWith(byte[] data, int offset, int... expected) {
		if (data.length < offset + expected.length) {
			return false;
		}
		return Arrays.equals(Arrays.copyOfRange(data, offset, offset + expected.length),
				toBytes(expected));
	}

	private static byte[] toBytes(int[] values) {
		byte[] bytes = new byte[values.length];
		for (int i = 0; i < values.length; i++) {
			bytes[i] = (byte) values[i];
		}
		return bytes;
	}

}
