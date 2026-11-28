package tr.com.yavuzduran.common;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Business logic ("today", "tomorrow 10:00") uses this clock, zoned to {@code app.timezone}
 * (Europe/Istanbul). Storage and the JSON API stay in UTC.
 */
@Configuration(proxyBeanMethods = false)
class TimeConfig {

	@Bean
	Clock businessClock(AppProperties properties) {
		return Clock.system(properties.timezone());
	}

}
