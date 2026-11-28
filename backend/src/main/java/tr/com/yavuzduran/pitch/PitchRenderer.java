package tr.com.yavuzduran.pitch;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import tr.com.yavuzduran.project.Project;

/**
 * Fills {@code {placeholder}} fields of a template from a project. A line whose placeholders are all empty is
 * dropped, so a template can list optional fields one per line. Unknown placeholders stay as written.
 */
final class PitchRenderer {

	static final List<String> PLACEHOLDERS = List.of("project_name", "location", "price_range", "room_types",
			"payment_plan", "delivery", "highlights", "agent_name");

	private static final Locale TR = Locale.forLanguageTag("tr");

	private static final Pattern PLACEHOLDER = Pattern.compile("\\{([a-z_]+)}");

	private static final DateTimeFormatter MONTH_YEAR = DateTimeFormatter.ofPattern("MMMM yyyy", TR);

	private PitchRenderer() {
	}

	static String render(String template, Project p, String agentName) {
		Map<String, String> values = new LinkedHashMap<>();
		values.put("project_name", p.getName());
		values.put("location", nullToEmpty(p.getLocation()));
		values.put("price_range", priceRange(p.getPriceMin(), p.getPriceMax()));
		values.put("room_types", String.join(", ", p.getRoomTypes()));
		values.put("payment_plan", nullToEmpty(p.getPaymentPlan()));
		values.put("delivery", delivery(p.getDeliveryDate()));
		values.put("highlights", highlights(p.getHighlights()));
		values.put("agent_name", nullToEmpty(agentName));

		StringBuilder out = new StringBuilder();
		for (String line : template.replace("\r\n", "\n").split("\n", -1)) {
			Matcher m = PLACEHOLDER.matcher(line);
			boolean hasKnown = false;
			boolean anyFilled = false;
			StringBuilder rendered = new StringBuilder();
			while (m.find()) {
				String value = values.get(m.group(1));
				if (value == null) {
					m.appendReplacement(rendered, Matcher.quoteReplacement(m.group()));
					continue;
				}
				hasKnown = true;
				anyFilled |= !value.isBlank();
				m.appendReplacement(rendered, Matcher.quoteReplacement(value));
			}
			m.appendTail(rendered);
			if (hasKnown && !anyFilled) {
				continue;
			}
			out.append(rendered).append('\n');
		}
		return out.toString().replaceAll("\n{3,}", "\n\n").strip();
	}

	static String priceRange(BigDecimal min, BigDecimal max) {
		if (min != null && max != null) {
			return min.compareTo(max) == 0 ? money(min) : money(min) + " – " + money(max);
		}
		if (min != null) {
			return money(min) + "'den başlayan fiyatlarla";
		}
		if (max != null) {
			return money(max) + "'ye kadar";
		}
		return "";
	}

	private static String money(BigDecimal value) {
		var format = new DecimalFormat("#,##0", DecimalFormatSymbols.getInstance(TR));
		return format.format(value) + " TL";
	}

	private static String delivery(LocalDate date) {
		if (date == null) {
			return "";
		}
		String text = MONTH_YEAR.format(date);
		return text.substring(0, 1).toUpperCase(TR) + text.substring(1);
	}

	private static String highlights(String text) {
		if (text == null) {
			return "";
		}
		return text.lines()
			.map(l -> l.replaceFirst("^[-•*]\\s*", "").strip())
			.filter(l -> !l.isEmpty())
			.map(l -> "• " + l)
			.collect(Collectors.joining("\n"));
	}

	private static String nullToEmpty(String value) {
		return value == null ? "" : value.strip();
	}

}
