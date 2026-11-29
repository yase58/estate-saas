package tr.com.yavuzduran.stt;

import java.util.Locale;
import java.util.Map;

import tr.com.yavuzduran.common.BadRequestException;

/** Recording types accepted for transcription (base type without codec parameters) and their file extensions. */
public final class AudioTypes {

	public static final long MAX_BYTES = 50L * 1024 * 1024;

	private static final Map<String, String> TYPES = Map.of("audio/webm", "webm", "video/webm", "webm", "audio/ogg",
			"ogg", "audio/mp4", "m4a", "audio/x-m4a", "m4a", "audio/aac", "aac", "audio/mpeg", "mp3", "audio/wav",
			"wav", "audio/x-wav", "wav");

	private AudioTypes() {
	}

	/** File extension for a recording type; rejects anything else with a user-facing 400. */
	public static String extension(String contentType) {
		String ext = contentType == null ? null : TYPES.get(baseType(contentType));
		if (ext == null) {
			throw new BadRequestException("Desteklenmeyen ses biçimi: " + contentType);
		}
		return ext;
	}

	public static String baseType(String contentType) {
		return contentType.split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
	}

	public static void checkSize(long size) {
		if (size <= 0 || size > MAX_BYTES) {
			throw new BadRequestException("Ses kaydı boş ya da çok büyük (en fazla 50 MB)");
		}
	}

	/** Generic reason for the user; tool output may contain paths, so details stay in the log. */
	public static String userMessage(RuntimeException ex) {
		String message = ex.getMessage() == null ? "" : ex.getMessage();
		if (message.contains("quota")) {
			return "Ofisin bu ayki ses çevirme kotası doldu";
		}
		if (message.contains("timed out")) {
			return "Yazıya çevirme zaman aşımına uğradı";
		}
		if (message.contains("model")) {
			return "Ses tanıma modeli hazır değil";
		}
		return "Ses dosyası okunamadı ya da yazıya çevrilemedi";
	}

}
