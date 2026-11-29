package tr.com.yavuzduran.importing;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.ZoneId;

import org.junit.jupiter.api.Test;

/** WhatsApp export layouts (#13). */
class WhatsAppChatParserTest {

	static final ZoneId IST = ZoneId.of("Europe/Istanbul");

	@Test
	void androidTurkishWithMultiLineSystemLinesAndAttachments() {
		String txt = """
				12.03.2026 09:15 - Mesajlar ve aramalar uçtan uca şifrelidir.
				12.03.2026 09:16 - Ali Veli: Merhaba, ilan hâlâ duruyor mu?
				İkinci satır
				12.03.2026 09:20 - Demo Yönetici: Evet, duruyor.
				13.03.2026 18:02 - Ali Veli: PTT-20260313-WA0001.opus (dosya ekli)
				13.03.2026 18:03 - Ali Veli: <Medya dahil edilmedi>
				""";
		var messages = WhatsAppChatParser.messages(txt, IST);
		assertThat(messages).hasSize(4);
		assertThat(messages.get(0).sender()).isEqualTo("Ali Veli");
		assertThat(messages.get(0).text()).isEqualTo("Merhaba, ilan hâlâ duruyor mu?\nİkinci satır");
		assertThat(messages.get(0).occurredAt()).isEqualTo(Instant.parse("2026-03-12T06:16:00Z"));
		assertThat(messages.get(2).attachment()).isEqualTo("PTT-20260313-WA0001.opus");
		assertThat(messages.get(3).text()).isEqualTo("<Medya dahil edilmedi>");
	}

	@Test
	void iosEnglishMonthFirstWithSeconds() {
		String txt = "[3/25/26, 9:05:12 PM] +90 532 123 45 67: Hi\n"
				+ "[3/25/26, 9:06:00 PM] Me: ‎<attached: 00000012-AUDIO-2026-03-25-21-06-00.opus>\n";
		var messages = WhatsAppChatParser.messages(txt, IST);
		assertThat(messages).hasSize(2);
		assertThat(messages.get(0).occurredAt()).isEqualTo(Instant.parse("2026-03-25T18:05:12Z"));
		assertThat(messages.get(0).sender()).isEqualTo("+90 532 123 45 67");
		assertThat(messages.get(1).attachment()).isEqualTo("00000012-AUDIO-2026-03-25-21-06-00.opus");
	}

	@Test
	void titleComesFromTheFileName() {
		assertThat(WhatsAppChatParser.title("WhatsApp Chat with Ali Veli.txt")).isEqualTo("Ali Veli");
		assertThat(WhatsAppChatParser.title("WhatsApp Sohbeti - Ayşe Yılmaz.zip")).isEqualTo("Ayşe Yılmaz");
		assertThat(WhatsAppChatParser.title("_chat.txt")).isNull();
	}

}
