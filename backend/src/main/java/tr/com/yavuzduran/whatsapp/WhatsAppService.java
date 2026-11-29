package tr.com.yavuzduran.whatsapp;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.common.BadRequestException;
import tr.com.yavuzduran.common.ConflictException;
import tr.com.yavuzduran.common.SecretBox;
import tr.com.yavuzduran.whatsapp.WhatsAppGraph.WhatsAppGraphException;
import tr.com.yavuzduran.whatsapp.dto.WhatsAppConnectRequest;
import tr.com.yavuzduran.whatsapp.dto.WhatsAppConnectionResponse;

/** Connecting a user's own WhatsApp Business number (#25). */
@Service
public class WhatsAppService {

	static final String WEBHOOK_PATH = "/api/whatsapp/webhook/";

	private final WhatsAppConnectionRepository connections;

	private final WhatsAppGraph graph;

	private final SecretBox secrets;

	private final JdbcTemplate jdbc;

	private final TransactionTemplate tx;

	WhatsAppService(WhatsAppConnectionRepository connections, WhatsAppGraph graph, SecretBox secrets,
			JdbcTemplate jdbc, TransactionTemplate tx) {
		this.connections = connections;
		this.graph = graph;
		this.secrets = secrets;
		this.jdbc = jdbc;
		this.tx = tx;
	}

	@Transactional(readOnly = true)
	public WhatsAppConnectionResponse get(CurrentUser user) {
		return connections.findByUserId(user.userId()).map(WhatsAppService::response).orElse(WhatsAppConnectionResponse.none());
	}

	/**
	 * Checks the credentials with Meta, then stores them. Reconnecting keeps the webhook URL and verify token, so
	 * the Meta app need not be changed when a token is renewed.
	 */
	public WhatsAppConnectionResponse connect(CurrentUser user, WhatsAppConnectRequest request) {
		String phoneNumberId = request.phoneNumberId().strip();
		String token = request.accessToken().strip();
		String appSecret = request.appSecret().strip();
		WhatsAppGraph.PhoneNumber number;
		try {
			// outside any transaction: an HTTP call must not hold a database connection
			number = graph.phoneNumber(phoneNumberId, token);
		}
		catch (WhatsAppGraphException ex) {
			throw new BadRequestException("Meta bu bilgileri kabul etmedi: " + ex.getMessage());
		}
		return tx.execute(s -> {
			var connection = connections.findLockedByUserId(user.userId())
				.orElseGet(() -> new WhatsAppConnection(user.userId(), SecretBox.randomToken()));
			if (Boolean.TRUE.equals(jdbc.queryForObject("select whatsapp_number_taken(?, ?)", Boolean.class,
					phoneNumberId, connection.isNew() ? null : connection.getId()))) {
				throw new ConflictException("Bu WhatsApp numarası zaten bağlı");
			}
			connection.configure(phoneNumberId, number.displayPhoneNumber(), secrets.encrypt(token),
					secrets.encrypt(appSecret));
			return response(connections.saveAndFlush(connection));
		});
	}

	@Transactional
	public void disconnect(CurrentUser user) {
		connections.findByUserId(user.userId()).ifPresent(connections::delete);
	}

	private static WhatsAppConnectionResponse response(WhatsAppConnection c) {
		return new WhatsAppConnectionResponse(true, c.getPhoneNumberId(), c.getDisplayPhone(), WEBHOOK_PATH + c.getId(),
				c.getVerifyToken(), c.getLastEventAt(), c.getLastError());
	}

}
