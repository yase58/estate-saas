package tr.com.yavuzduran.stt;

import java.nio.file.Path;

/** Turns a recording into Turkish text, locally. No audio or text ever leaves the server (ADR-0002). */
public interface SpeechToText {

	/**
	 * @param audio any format ffmpeg can read (webm/opus, mp4/aac, ogg, wav, mp3)
	 * @return the transcript, possibly empty for silence
	 * @throws TranscriptionException when the tools fail or time out
	 */
	String transcribe(Path audio);

}
