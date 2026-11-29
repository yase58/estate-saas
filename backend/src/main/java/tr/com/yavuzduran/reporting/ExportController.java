package tr.com.yavuzduran.reporting;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.customer.Temperature;
import tr.com.yavuzduran.inquiry.InquiryStatus;
import tr.com.yavuzduran.listing.DealType;
import tr.com.yavuzduran.listing.ListingStatus;

/** Downloads of filtered lists as {@code csv} or {@code xlsx} (#19). */
@RestController
@RequestMapping("/exports")
class ExportController {

	enum Format {
		CSV, XLSX
	}

	private final ExportService exports;

	private final java.time.ZoneId zone;

	ExportController(ExportService exports, tr.com.yavuzduran.common.AppProperties properties) {
		this.exports = exports;
		this.zone = properties.timezone();
	}

	@GetMapping("/customers")
	ResponseEntity<byte[]> customers(@AuthenticationPrincipal CurrentUser user, @RequestHeader(value = "Sec-Fetch-Site", required = false) String site,
			@RequestParam(defaultValue = "XLSX") Format format, @RequestParam(required = false) Temperature temperature,
			@RequestParam(required = false) String tag) {
		sameSite(site);
		return file(exports.customers(user, temperature, tag), "musteriler", format);
	}

	@GetMapping("/inquiries")
	ResponseEntity<byte[]> inquiries(@AuthenticationPrincipal CurrentUser user, @RequestHeader(value = "Sec-Fetch-Site", required = false) String site,
			@RequestParam(defaultValue = "XLSX") Format format, @RequestParam(required = false) InquiryStatus status) {
		sameSite(site);
		return file(exports.inquiries(user, status), "talepler", format);
	}

	@GetMapping("/listings")
	ResponseEntity<byte[]> listings(@AuthenticationPrincipal CurrentUser user, @RequestHeader(value = "Sec-Fetch-Site", required = false) String site,
			@RequestParam(defaultValue = "XLSX") Format format, @RequestParam(required = false) ListingStatus status,
			@RequestParam(required = false) DealType dealType) {
		sameSite(site);
		return file(exports.listings(user, status, dealType), "ilanlar", format);
	}

	/**
	 * Exports are links (GET) but are audited: a link from another site must not start one in the user's name.
	 * Browsers send Sec-Fetch-Site; clients without it (tests, scripts) are allowed.
	 */
	private static void sameSite(String site) {
		if (site != null && !site.equals("same-origin") && !site.equals("none")) {
			throw new tr.com.yavuzduran.common.ForbiddenException("Dışa aktarma yalnızca uygulamanın içinden başlatılabilir");
		}
	}

	private ResponseEntity<byte[]> file(Table table, String name, Format format) {
		boolean csv = format == Format.CSV;
		String fileName = name + "-" + LocalDate.now(zone) + (csv ? ".csv" : ".xlsx");
		return ResponseEntity.ok()
			.contentType(csv ? new MediaType("text", "csv", StandardCharsets.UTF_8)
					: MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
			.header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(fileName).build().toString())
			.header(HttpHeaders.CACHE_CONTROL, "no-store")
			.body(csv ? table.csv() : table.xlsx());
	}

}
