package tr.com.yavuzduran.whatsapp;

import java.util.UUID;

import tr.com.yavuzduran.tenant.TenantJobRequest;

/** Background job: download a WhatsApp voice message from Meta and add it, transcribed, to the history (#25). */
public record FetchWhatsAppAudio(UUID tenantId, UUID connectionId, UUID customerId, String mediaId, String identity,
		long occurredAtEpochSecond, String sender) implements TenantJobRequest {

	@Override
	public Class<FetchWhatsAppAudioHandler> getJobRequestHandler() {
		return FetchWhatsAppAudioHandler.class;
	}

}
