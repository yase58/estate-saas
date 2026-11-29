package tr.com.yavuzduran.importing.dto;

/**
 * @param alreadyThere messages skipped because an earlier import already added them
 * @param voiceMessages voice messages queued for transcription
 */
public record WhatsAppImportResponse(int imported, int alreadyThere, int voiceMessages) {
}
