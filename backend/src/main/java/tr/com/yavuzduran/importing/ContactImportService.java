package tr.com.yavuzduran.importing;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.common.BadRequestException;
import tr.com.yavuzduran.common.ConflictException;
import tr.com.yavuzduran.common.NotFoundException;
import tr.com.yavuzduran.common.PhoneNumbers;
import tr.com.yavuzduran.customer.CustomerService;
import tr.com.yavuzduran.customer.Temperature;
import tr.com.yavuzduran.customer.dto.CustomerRequest;
import tr.com.yavuzduran.importing.dto.ContactImportRequest;
import tr.com.yavuzduran.importing.dto.ContactImportResponse;
import tr.com.yavuzduran.importing.dto.ContactPreviewResponse;
import tr.com.yavuzduran.importing.dto.ImportRow;
import tr.com.yavuzduran.importing.dto.PreviewStatus;

/**
 * Contact import (#12) in two steps: a preview that normalises numbers and finds conflicts with the office's
 * customers, then the import the agent confirmed (create, merge into an existing customer, or skip per row).
 * Imported leads start cold; nothing an agent wrote is overwritten by a merge.
 */
@Service
public class ContactImportService {

	private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");

	private final CustomerService customers;

	private final PhoneNumbers phones;

	private final TransactionTemplate tx;

	private final tr.com.yavuzduran.audit.AuditService audit;

	ContactImportService(CustomerService customers, PhoneNumbers phones, TransactionTemplate tx,
			tr.com.yavuzduran.audit.AuditService audit) {
		this.audit = audit;
		this.customers = customers;
		this.phones = phones;
		this.tx = tx;
	}

	public List<ContactPreviewResponse> preview(CurrentUser user, List<ContactRow> rows) {
		var result = new ArrayList<ContactPreviewResponse>();
		Set<String> seen = new HashSet<>();
		for (int i = 0; i < rows.size(); i++) {
			var row = rows.get(i);
			String name = clean(row.name(), 160);
			String email = validEmail(row.email());
			String phone;
			try {
				phone = phones.normalize(row.phone());
			}
			catch (BadRequestException ex) {
				result.add(new ContactPreviewResponse(i, name, row.phone(), null, email, PreviewStatus.INVALID,
						"Telefon numarası geçersiz", null, null, null));
				continue;
			}
			if (phone == null) {
				result.add(new ContactPreviewResponse(i, name, row.phone(), null, email, PreviewStatus.INVALID,
						"Telefon numarası yok", null, null, null));
				continue;
			}
			if (!seen.add(phone)) {
				result.add(new ContactPreviewResponse(i, name, row.phone(), phone, email, PreviewStatus.DUPLICATE,
						"Bu numara listede daha önce geçiyor", null, null, null));
				continue;
			}
			var check = customers.checkPhone(user, phone, null);
			if (check.exists()) {
				result.add(new ContactPreviewResponse(i, name, row.phone(), phone, email, PreviewStatus.EXISTS,
						null, check.customerId(), check.customerName(), check.ownerName()));
			}
			else {
				result.add(new ContactPreviewResponse(i, name, row.phone(), phone, email, PreviewStatus.NEW, null,
						null, null, null));
			}
		}
		return result;
	}

	/** Each row in its own transaction, so one bad row does not stop the rest. */
	public ContactImportResponse importContacts(CurrentUser user, ContactImportRequest request) {
		int created = 0;
		int merged = 0;
		int skipped = 0;
		var problems = new ArrayList<String>();
		for (ImportRow row : request.rows()) {
			String label = row.name() != null && !row.name().isBlank() ? row.name() : String.valueOf(row.phone());
			try {
				switch (row.action()) {
					case SKIP -> skipped++;
					case CREATE -> {
						create(user, row, request);
						created++;
					}
					case MERGE -> {
						if (row.mergeIntoCustomerId() == null) {
							throw new BadRequestException("Birleştirilecek müşteri seçilmedi");
						}
						tx.executeWithoutResult(s -> customers.mergeImport(user, row.mergeIntoCustomerId(),
								request.tags(), validEmail(row.email())));
						merged++;
					}
				}
			}
			catch (ConflictException ex) {
				skipped++;
				problems.add(label + ": numara ofiste zaten kayıtlı");
			}
			catch (BadRequestException | NotFoundException ex) {
				skipped++;
				problems.add(label + ": " + ex.getMessage());
			}
		}
		if (created + merged > 0) {
			audit.record(user, tr.com.yavuzduran.audit.AuditAction.CONTACTS_IMPORTED, null, null,
					created + " yeni, " + merged + " birleştirilen kişi");
		}
		return new ContactImportResponse(created, merged, skipped, problems);
	}

	private void create(CurrentUser user, ImportRow row, ContactImportRequest request) {
		String phone = phones.normalize(row.phone());
		String name = clean(row.name(), 160);
		if (name == null) {
			if (phone == null) {
				throw new BadRequestException("İsim ve telefon yok");
			}
			name = phone;
		}
		var customer = new CustomerRequest(name, phone, validEmail(row.email()), Temperature.COLD, 30, null, null, null,
				"", request.tags(), request.ownerUserId(), request.source());
		customers.create(user, customer, false);
	}

	private static String validEmail(String email) {
		return email != null && EMAIL.matcher(email.trim()).matches() && email.length() <= 254 ? email.trim() : null;
	}

	private static String clean(String value, int max) {
		if (value == null || value.isBlank()) {
			return null;
		}
		String v = value.trim().replaceAll("\\s+", " ");
		return v.length() > max ? v.substring(0, max) : v;
	}

}
