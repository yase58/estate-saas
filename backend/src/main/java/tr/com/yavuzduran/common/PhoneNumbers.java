package tr.com.yavuzduran.common;

import com.google.i18n.phonenumbers.NumberParseException;
import com.google.i18n.phonenumbers.PhoneNumberUtil;
import com.google.i18n.phonenumbers.PhoneNumberUtil.PhoneNumberFormat;

import org.springframework.stereotype.Component;

/** Normalises phone numbers to E.164 ({@code +905321234567}); numbers without a country code are Turkish. */
@Component
public class PhoneNumbers {

	private static final PhoneNumberUtil UTIL = PhoneNumberUtil.getInstance();

	private final String defaultRegion;

	public PhoneNumbers(AppProperties properties) {
		this.defaultRegion = properties.defaultRegion();
	}

	/** @return the E.164 form, or {@code null} for blank input */
	public String normalize(String raw) {
		if (raw == null || raw.isBlank()) {
			return null;
		}
		try {
			var number = UTIL.parse(raw, defaultRegion);
			if (!UTIL.isValidNumber(number)) {
				throw new IllegalArgumentException("Geçersiz telefon numarası: " + raw);
			}
			return UTIL.format(number, PhoneNumberFormat.E164);
		}
		catch (NumberParseException ex) {
			throw new IllegalArgumentException("Geçersiz telefon numarası: " + raw, ex);
		}
	}

}
