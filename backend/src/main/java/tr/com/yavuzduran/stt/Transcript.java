package tr.com.yavuzduran.stt;

/** What speech-to-text heard, and how long the recording was (metered against the office's monthly quota). */
public record Transcript(String text, long audioSeconds) {
}
