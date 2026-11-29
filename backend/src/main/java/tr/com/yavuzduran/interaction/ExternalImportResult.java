package tr.com.yavuzduran.interaction;

/** @param voiceMessages voice messages queued for transcription */
public record ExternalImportResult(int imported, int alreadyThere, int voiceMessages) {
}
