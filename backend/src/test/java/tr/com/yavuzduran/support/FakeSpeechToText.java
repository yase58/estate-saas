package tr.com.yavuzduran.support;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

import tr.com.yavuzduran.stt.SpeechToText;
import tr.com.yavuzduran.stt.Transcript;
import tr.com.yavuzduran.stt.TranscriptionException;

/**
 * Test double for whisper: returns the uploaded "audio" bytes as text, or fails when they start with "FAIL" and
 * {@link #failing} is on. Lets tests drive the whole PENDING -> DONE/FAILED flow without the native tools.
 */
public class FakeSpeechToText implements SpeechToText {

	public static volatile boolean failing = true;

	@Override
	public Transcript transcribe(Path audio, String contentType) {
		try {
			String content = Files.readString(audio);
			if (content.startsWith("FAIL") && failing) {
				throw new TranscriptionException("whisper exited with 1: simulated failure");
			}
			// every fake recording counts as one minute against the quota
			return new Transcript(content.replaceFirst("^FAIL", "").strip(), 60);
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

}
