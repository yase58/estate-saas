package tr.com.yavuzduran.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import tr.com.yavuzduran.stt.SpeechToText;
import tr.com.yavuzduran.whatsapp.WhatsAppGraph;

@TestConfiguration(proxyBeanMethods = false)
class TestBeans {

	@Bean
	@Primary
	SpeechToText fakeSpeechToText() {
		return new FakeSpeechToText();
	}

	@Bean
	@Primary
	WhatsAppGraph fakeWhatsAppGraph() {
		return new FakeWhatsAppGraph();
	}

}
