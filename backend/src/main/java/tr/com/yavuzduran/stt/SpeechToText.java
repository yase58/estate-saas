package tr.com.yavuzduran.stt;

import java.nio.file.Path;

/** Turns a recording into Turkish text, locally. No audio or text ever leaves the server (ADR-0002). */
public interface SpeechToText {

	/**
	 * @param audio       the uploaded recording
	 * @param contentType its accepted media type; decides the decoder, the file's own content never does
	 * @return the transcript, possibly empty for silence
	 * @throws TranscriptionException when the tools fail or time out
	 */
	Transcript transcribe(Path audio, String contentType);

}
