package tr.com.yavuzduran.reporting;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import tr.com.yavuzduran.audit.AuditAction;
import tr.com.yavuzduran.audit.AuditService;
import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.common.AppProperties;
import tr.com.yavuzduran.customer.CustomerFilter;
import tr.com.yavuzduran.customer.CustomerService;
import tr.com.yavuzduran.customer.Temperature;
import tr.com.yavuzduran.inquiry.InquiryService;
import tr.com.yavuzduran.inquiry.InquiryStatus;
import tr.com.yavuzduran.listing.DealType;
import tr.com.yavuzduran.listing.ListingFilter;
import tr.com.yavuzduran.listing.ListingService;
import tr.com.yavuzduran.listing.ListingStatus;

/**
 * Filtered exports of customers, inquiries and listings (#19). Each goes through the feature's own list, so an
 * agent exports only what they see; every export is written to the audit log.
 */
@Service
public class ExportService {

	static final int MAX_ROWS = 10_000;

	private static final Map<String, String> LABELS = Map.ofEntries(Map.entry("COLD", "Soğuk"),
			Map.entry("WARM", "Ilık"), Map.entry("HOT", "Sıcak"), Map.entry("POSITIVE", "Olumlu"),
			Map.entry("PASSIVE", "Pasif"), Map.entry("SALE", "Satılık"), Map.entry("RENT", "Kiralık"),
			Map.entry("APARTMENT", "Daire"), Map.entry("VILLA", "Villa"), Map.entry("DETACHED", "Müstakil"),
			Map.entry("LAND", "Arsa"), Map.entry("COMMERCIAL", "İşyeri"), Map.entry("ACTIVE", "Aktif"),
			Map.entry("CLOSED", "Kapandı"), Map.entry("OPEN", "Açık"), Map.entry("PRIVATE", "Sadece ofis"),
			Map.entry("POOL_MASKED", "Havuzda, gizli"), Map.entry("POOL_OPEN", "Havuzda, açık"));

	private final CustomerService customers;

	private final InquiryService inquiries;

	private final ListingService listings;

	private final AuditService audit;

	private final DateTimeFormatter dateTime;

	ExportService(CustomerService customers, InquiryService inquiries, ListingService listings, AuditService audit,
			AppProperties properties) {
		this.customers = customers;
		this.inquiries = inquiries;
		this.listings = listings;
		this.audit = audit;
		this.dateTime = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm").withZone(properties.timezone());
	}

	@Transactional
	public Table customers(CurrentUser user, Temperature temperature, String tag) {
		var page = customers.search(user, new CustomerFilter(null, temperature == null ? null : Set.of(temperature),
				null, null, tag, null, null), null, 0, MAX_ROWS);
		var rows = new ArrayList<List<String>>();
		for (var c : page.items()) {
			rows.add(List.of(c.fullName(), nz(c.phone()), nz(c.email()), label(c.temperature().name()),
					String.valueOf(c.score()), money(c.budgetMin()), money(c.budgetMax()), nz(c.budgetNote()),
					String.join(", ", c.tags()), nz(c.source()), nz(c.ownerName()), time(c.lastContactAt()),
					time(c.createdAt())));
		}
		audit(user, "Müşteriler", rows.size(), page.total(), (temperature == null ? "" : label(temperature.name()))
				+ (tag == null ? "" : " #" + tag));
		return new Table("Müşteriler", List.of("Ad soyad", "Telefon", "E-posta", "Durum", "Puan", "Bütçe en az",
				"Bütçe en çok", "Ödeme notu", "İlgilendiği projeler", "Kaynak", "Danışman", "Son görüşme", "Eklenme"),
				rows);
	}

	@Transactional
	public Table inquiries(CurrentUser user, InquiryStatus status) {
		var rows = new ArrayList<List<String>>();
		var all = inquiries.list(user, null, status);
		for (var i : all.stream().limit(MAX_ROWS).toList()) {
			rows.add(List.of(i.customerName(), label(i.dealType().name()), label(i.propertyType().name()),
					i.locationText(), String.join(", ", i.roomTypes()), range(i.areaMin(), i.areaMax()),
					money(i.budgetMin()), money(i.budgetMax()), i.mortgage() ? "Evet" : "Hayır",
					label(i.status().name()), label(i.visibility().name()), nz(i.ownerName()), time(i.createdAt())));
		}
		audit(user, "Talepler", rows.size(), all.size(), status == null ? "" : label(status.name()));
		return new Table("Talepler", List.of("Müşteri", "İşlem", "Tür", "Konum", "Oda", "Alan (m²)",
				"Bütçe en az", "Bütçe en çok", "Kredi", "Durum", "Ortak havuz", "Danışman", "Eklenme"), rows);
	}

	@Transactional
	public Table listings(CurrentUser user, ListingStatus status, DealType dealType) {
		var page = listings.search(user, new ListingFilter(null, dealType, null, status, null, null, null), 0, MAX_ROWS);
		var rows = new ArrayList<List<String>>();
		for (var l : page.items()) {
			String location = String.join(", ", java.util.stream.Stream
				.of(l.location().neighbourhood(), l.location().district(), l.location().province())
				.filter(java.util.Objects::nonNull)
				.toList());
			rows.add(List.of(l.title(), label(l.dealType().name()), label(l.propertyType().name()),
					label(l.status().name()), location, nz(l.address()), money(l.price()),
					l.areaGross() == null ? "" : l.areaGross().toString(), l.areaNet() == null ? "" : l.areaNet().toString(),
					nz(l.roomType()), nz(l.floor()), nz(l.contactName()), nz(l.contactPhone()),
					label(l.visibility().name()), nz(l.ownerName()), time(l.createdAt())));
		}
		audit(user, "İlanlar", rows.size(), page.total(), (status == null ? "" : label(status.name()))
				+ (dealType == null ? "" : " " + label(dealType.name())));
		return new Table("İlanlar", List.of("Başlık", "İşlem", "Tür", "Durum", "Konum", "Adres", "Fiyat",
				"Brüt m²", "Net m²", "Oda", "Kat", "Mal sahibi", "Mal sahibi telefonu", "Ortak havuz", "Danışman",
				"Eklenme"), rows);
	}

	private void audit(CurrentUser user, String what, int count, long total, String filter) {
		String rows = count < total ? "ilk " + count + " / toplam " + total + " satır" : count + " satır";
		audit.record(user, AuditAction.EXPORT, null, null,
				what + ": " + rows + (filter.isBlank() ? "" : " (" + filter.strip() + ")"));
	}

	private static String label(String code) {
		return LABELS.getOrDefault(code, code);
	}

	private static String nz(String s) {
		return s == null ? "" : s;
	}

	private static String money(BigDecimal value) {
		return value == null ? "" : value.stripTrailingZeros().toPlainString();
	}

	private static String range(Integer min, Integer max) {
		return min == null && max == null ? "" : (min == null ? "" : min) + "–" + (max == null ? "" : max);
	}

	private String time(Instant at) {
		return at == null ? "" : dateTime.format(at);
	}

	static ZoneId zone(AppProperties p) {
		return p.timezone();
	}

}
