package tr.com.yavuzduran.whatsapp;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import org.springframework.stereotype.Component;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import tr.com.yavuzduran.common.AppProperties;

/**
 * Graph API over HTTPS. Only the configured Graph host and Meta's media CDN are ever called, so stored or received
 * data cannot point the server at other addresses.
 */
@Component
class HttpWhatsAppGraph implements WhatsAppGraph {

	private final HttpClient http = HttpClient.newBuilder()
		.connectTimeout(Duration.ofSeconds(10))
		.followRedirects(HttpClient.Redirect.NEVER)
		.build();

	private final String graphUrl;

	private final JsonMapper json;

	HttpWhatsAppGraph(AppProperties properties, JsonMapper json) {
		this.graphUrl = properties.whatsapp().graphUrl().replaceAll("/+$", "");
		this.json = json;
	}

	@Override
	public PhoneNumber phoneNumber(String phoneNumberId, String accessToken) {
		JsonNode node = getJson(graphUrl + "/" + enc(phoneNumberId) + "?fields=display_phone_number,verified_name",
				accessToken);
		return new PhoneNumber(text(node, "display_phone_number"), text(node, "verified_name"));
	}

	@Override
	public Media media(String mediaId, String accessToken, long maxBytes) {
		JsonNode meta = getJson(graphUrl + "/" + enc(mediaId), accessToken);
		String url = text(meta, "url");
		URI uri = url == null ? null : URI.create(url);
		if (uri == null || !"https".equals(uri.getScheme()) || uri.getHost() == null
				|| !(uri.getHost().equals("lookaside.fbsbx.com") || uri.getHost().endsWith(".fbsbx.com"))) {
			throw new WhatsAppGraphException("Unexpected media URL host");
		}
		try {
			var response = http.send(request(uri, accessToken), HttpResponse.BodyHandlers.ofInputStream());
			try (InputStream in = response.body()) {
				if (response.statusCode() != 200) {
					throw new WhatsAppGraphException("Media download failed: HTTP " + response.statusCode());
				}
				byte[] bytes = in.readNBytes((int) Math.min(Integer.MAX_VALUE - 8, maxBytes + 1));
				if (bytes.length > maxBytes) {
					throw new WhatsAppGraphException("Media file too large");
				}
				return new Media(bytes, text(meta, "mime_type"));
			}
		}
		catch (IOException ex) {
			throw new WhatsAppGraphException("Media download failed: " + ex.getMessage());
		}
		catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
			throw new WhatsAppGraphException("Interrupted");
		}
	}

	private JsonNode getJson(String url, String accessToken) {
		try {
			var response = http.send(request(URI.create(url), accessToken),
					HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
			if (response.statusCode() != 200) {
				JsonNode error = json.readTree(response.body()).path("error");
				String message = text(error, "message");
				throw new WhatsAppGraphException(message != null ? message : "HTTP " + response.statusCode());
			}
			return json.readTree(response.body());
		}
		catch (IOException ex) {
			throw new WhatsAppGraphException("Graph API unreachable: " + ex.getMessage());
		}
		catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
			throw new WhatsAppGraphException("Interrupted");
		}
		catch (tools.jackson.core.JacksonException ex) {
			throw new WhatsAppGraphException("Unexpected Graph API response");
		}
	}

	private static HttpRequest request(URI uri, String accessToken) {
		return HttpRequest.newBuilder(uri)
			.timeout(Duration.ofSeconds(30))
			.header("Authorization", "Bearer " + accessToken)
			.GET()
			.build();
	}

	private static String enc(String s) {
		return URLEncoder.encode(s, StandardCharsets.UTF_8);
	}

	static String text(JsonNode node, String field) {
		JsonNode value = node == null ? null : node.get(field);
		return value == null || value.isNull() || value.isMissingNode() ? null : value.asString();
	}

}
