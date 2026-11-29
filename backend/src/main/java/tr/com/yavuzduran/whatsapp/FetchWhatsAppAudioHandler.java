package tr.com.yavuzduran.whatsapp;

import org.springframework.stereotype.Component;

import tr.com.yavuzduran.tenant.TenantJobHandler;

@Component
public class FetchWhatsAppAudioHandler extends TenantJobHandler<FetchWhatsAppAudio> {

	private final WhatsAppWebhookService webhooks;

	private final WhatsAppGraph graph;

	FetchWhatsAppAudioHandler(WhatsAppWebhookService webhooks, WhatsAppGraph graph) {
		this.webhooks = webhooks;
		this.graph = graph;
	}

	@Override
	protected void handle(FetchWhatsAppAudio job) {
		webhooks.importAudio(job, graph);
	}

}
