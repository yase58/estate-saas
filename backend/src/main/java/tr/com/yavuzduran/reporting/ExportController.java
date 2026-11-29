package tr.com.yavuzduran.reporting;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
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

	ExportController(ExportService exports) {
		this.exports = exports;
	}

	@GetMapping("/customers")
	ResponseEntity<byte[]> customers(@AuthenticationPrincipal CurrentUser user,
			@RequestParam(defaultValue = "XLSX") Format format, @RequestParam(required = false) Temperature temperature,
			@RequestParam(required = false) String tag) {
		return file(exports.customers(user, temperature, tag), "musteriler", format);
	}

	@GetMapping("/inquiries")
	ResponseEntity<byte[]> inquiries(@AuthenticationPrincipal CurrentUser user,
			@RequestParam(defaultValue = "XLSX") Format format, @RequestParam(required = false) InquiryStatus status) {
		return file(exports.inquiries(user, status), "talepler", format);
	}

	@GetMapping("/listings")
	ResponseEntity<byte[]> listings(@AuthenticationPrincipal CurrentUser user,
			@RequestParam(defaultValue = "XLSX") Format format, @RequestParam(required = false) ListingStatus status,
			@RequestParam(required = false) DealType dealType) {
		return file(exports.listings(user, status, dealType), "ilanlar", format);
	}

	private static ResponseEntity<byte[]> file(Table table, String name, Format format) {
		boolean csv = format == Format.CSV;
		String fileName = name + "-" + LocalDate.now() + (csv ? ".csv" : ".xlsx");
		return ResponseEntity.ok()
			.contentType(csv ? new MediaType("text", "csv", StandardCharsets.UTF_8)
					: MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
			.header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(fileName).build().toString())
			.header(HttpHeaders.CACHE_CONTROL, "no-store")
			.body(csv ? table.csv() : table.xlsx());
	}

}
