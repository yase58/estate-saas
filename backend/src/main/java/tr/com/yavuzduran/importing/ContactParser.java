package tr.com.yavuzduran.importing;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

import tr.com.yavuzduran.common.BadRequestException;

/**
 * Reads contacts from vCard ({@code .vcf}, also the quoted-printable exports of older phones), CSV (Google /
 * Outlook / hand-made, {@code ,} {@code ;} or tab separated, UTF-8 or Windows-1254) and Excel ({@code .xlsx}, first
 * sheet; read with the JDK, no Office library).
 */
final class ContactParser {

	static final int MAX_ROWS = 5000;

	private static final Locale TR = Locale.forLanguageTag("tr");

	private ContactParser() {
	}

	static List<ContactRow> parse(String fileName, byte[] content) {
		String name = fileName == null ? "" : fileName.toLowerCase(Locale.ROOT);
		List<ContactRow> rows;
		if (name.endsWith(".vcf") || name.endsWith(".vcard")) {
			rows = vcard(text(content));
		}
		else if (name.endsWith(".xlsx")) {
			rows = table(xlsx(content));
		}
		else if (name.endsWith(".csv") || name.endsWith(".txt")) {
			rows = table(csv(text(content)));
		}
		else {
			throw new BadRequestException("Desteklenen dosyalar: .vcf, .csv, .xlsx");
		}
		if (rows.size() > MAX_ROWS) {
			throw new BadRequestException("Bir seferde en fazla " + MAX_ROWS + " kişi aktarılabilir");
		}
		return rows;
	}

	// ---- vCard

	static List<ContactRow> vcard(String text) {
		var rows = new ArrayList<ContactRow>();
		// unfold continuation lines (RFC 6350: CRLF + space/tab); quoted-printable soft breaks end with "="
		String unfolded = text.replace("\r\n", "\n").replaceAll("\n[ \t]", "").replaceAll("=\n", "");
		String fn = null;
		String n = null;
		List<String[]> phones = new ArrayList<>();
		String email = null;
		for (String line : unfolded.split("\n")) {
			int colon = line.indexOf(':');
			if (colon < 0) {
				continue;
			}
			String head = line.substring(0, colon);
			String value = line.substring(colon + 1).trim();
			String[] params = head.split(";");
			String prop = params[0].toUpperCase(Locale.ROOT);
			int dot = prop.indexOf('.');
			if (dot >= 0) {
				prop = prop.substring(dot + 1); // "item1.TEL"
			}
			String upperHead = head.toUpperCase(Locale.ROOT);
			if (upperHead.contains("QUOTED-PRINTABLE")) {
				value = quotedPrintable(value, charset(head));
			}
			switch (prop) {
				case "BEGIN" -> {
					fn = null;
					n = null;
					phones = new ArrayList<>();
					email = null;
				}
				case "FN" -> fn = unescape(value);
				case "N" -> n = nameFromN(value);
				case "TEL" -> phones.add(new String[] { upperHead, value.replaceFirst("^tel:", "") });
				case "EMAIL" -> {
					if (email == null) {
						email = unescape(value);
					}
				}
				case "END" -> {
					String name = blank(fn) ? n : fn;
					String phone = phones.stream()
						.filter(p -> p[0].contains("CELL") || p[0].contains("MOBILE"))
						.map(p -> p[1])
						.findFirst()
						.orElse(phones.isEmpty() ? null : phones.getFirst()[1]);
					if (!blank(name) || !blank(phone)) {
						rows.add(new ContactRow(trim(name), trim(phone), trim(email)));
					}
				}
				default -> {
				}
			}
		}
		return rows;
	}

	private static String nameFromN(String value) {
		String[] parts = value.split(";", -1);
		String family = parts.length > 0 ? unescape(parts[0]) : "";
		String given = parts.length > 1 ? unescape(parts[1]) : "";
		String middle = parts.length > 2 ? unescape(parts[2]) : "";
		return String.join(" ", List.of(given, middle, family).stream().filter(s -> !s.isBlank()).toList());
	}

	private static Charset charset(String head) {
		for (String p : head.split(";")) {
			if (p.toUpperCase(Locale.ROOT).startsWith("CHARSET=")) {
				try {
					return Charset.forName(p.substring(8));
				}
				catch (RuntimeException ex) {
					return StandardCharsets.UTF_8;
				}
			}
		}
		return StandardCharsets.UTF_8;
	}

	static String quotedPrintable(String value, Charset charset) {
		var out = new ByteArrayOutputStream();
		for (int i = 0; i < value.length(); i++) {
			char c = value.charAt(i);
			if (c == '=' && i + 3 <= value.length()) {
				String hex = value.substring(i + 1, i + 3);
				if (hex.matches("[0-9A-Fa-f]{2}")) {
					out.write(Integer.parseInt(hex, 16));
					i += 2;
					continue;
				}
			}
			out.write(c);
		}
		return out.toString(charset);
	}

	private static String unescape(String value) {
		return value.replace("\\,", ",").replace("\\;", ";").replace("\\n", " ").replace("\\\\", "\\").trim();
	}

	// ---- tables (CSV, XLSX)

	/** Finds the name / phone / e-mail columns from a header row; without a header: name, phone, e-mail. */
	static List<ContactRow> table(List<List<String>> table) {
		if (table.isEmpty()) {
			return List.of();
		}
		var header = table.getFirst().stream().map(h -> h == null ? "" : h.trim().toLowerCase(TR)).toList();
		int name = -1, first = -1, middle = -1, last = -1, phone = -1, mobile = -1, email = -1;
		for (int i = 0; i < header.size(); i++) {
			String h = header.get(i);
			if (h.equals("name") || h.equals("ad soyad") || h.equals("adı soyadı") || h.equals("isim") || h.equals("ad")
					|| h.equals("display name") || h.equals("full name") || h.equals("müşteri") || h.equals("kişi")) {
				name = name < 0 ? i : name;
			}
			else if (h.equals("first name") || h.equals("given name") || h.equals("adı")) {
				first = first < 0 ? i : first;
			}
			else if (h.equals("middle name") || h.equals("additional name")) {
				middle = middle < 0 ? i : middle;
			}
			else if (h.equals("last name") || h.equals("family name") || h.equals("soyad") || h.equals("soyadı")) {
				last = last < 0 ? i : last;
			}
			else if (h.contains("mobile") || h.contains("cep")) {
				mobile = mobile < 0 ? i : mobile;
			}
			else if ((h.contains("phone") || h.contains("telefon") || h.equals("tel") || h.equals("numara"))
					&& !h.contains("type") && !h.contains("label") && !h.contains("tür")) {
				phone = phone < 0 ? i : phone;
			}
			else if ((h.contains("e-mail") || h.contains("email") || h.contains("e-posta") || h.contains("eposta"))
					&& !h.contains("type") && !h.contains("label")) {
				email = email < 0 ? i : email;
			}
		}
		boolean hasHeader = name >= 0 || first >= 0 || last >= 0 || phone >= 0 || mobile >= 0 || email >= 0;
		if (!hasHeader) {
			name = 0;
			phone = 1;
			email = 2;
		}
		int phoneCol = mobile >= 0 ? mobile : phone;
		var rows = new ArrayList<ContactRow>();
		for (int r = hasHeader ? 1 : 0; r < table.size(); r++) {
			var row = table.get(r);
			String fullName = cell(row, name);
			if (blank(fullName)) {
				fullName = String.join(" ", java.util.stream.Stream.of(cell(row, first), cell(row, middle), cell(row, last))
					.filter(s -> !blank(s))
					.toList());
			}
			String p = cell(row, phoneCol);
			if (blank(p) && phoneCol == mobile) {
				p = cell(row, phone);
			}
			if (p != null && p.contains(":::")) {
				p = p.split(":::")[0]; // Google: "0532 … ::: 0312 …"
			}
			String e = cell(row, email);
			if (!blank(fullName) || !blank(p)) {
				rows.add(new ContactRow(trim(fullName), trim(p), trim(e)));
			}
		}
		return rows;
	}

	private static String cell(List<String> row, int index) {
		return index >= 0 && index < row.size() ? row.get(index) : null;
	}

	static List<List<String>> csv(String text) {
		String body = text.replace("\r\n", "\n").replace('\r', '\n');
		String firstLine = body.lines().findFirst().orElse("");
		char sep = count(firstLine, ';') > count(firstLine, ',') ? ';' : ',';
		if (count(firstLine, '\t') > Math.max(count(firstLine, ';'), count(firstLine, ','))) {
			sep = '\t';
		}
		var rows = new ArrayList<List<String>>();
		var row = new ArrayList<String>();
		var cell = new StringBuilder();
		boolean quoted = false;
		for (int i = 0; i < body.length(); i++) {
			char c = body.charAt(i);
			if (quoted) {
				if (c == '"') {
					if (i + 1 < body.length() && body.charAt(i + 1) == '"') {
						cell.append('"');
						i++;
					}
					else {
						quoted = false;
					}
				}
				else {
					cell.append(c);
				}
			}
			else if (c == '"') {
				quoted = true;
			}
			else if (c == sep) {
				row.add(cell.toString());
				cell.setLength(0);
			}
			else if (c == '\n') {
				row.add(cell.toString());
				cell.setLength(0);
				if (!(row.size() == 1 && row.getFirst().isBlank())) {
					rows.add(row);
				}
				row = new ArrayList<>();
			}
			else {
				cell.append(c);
			}
		}
		if (cell.length() > 0 || !row.isEmpty()) {
			row.add(cell.toString());
			rows.add(row);
		}
		return rows;
	}

	private static int count(String s, char c) {
		return (int) s.chars().filter(x -> x == c).count();
	}

	static List<List<String>> xlsx(byte[] content) {
		Map<String, byte[]> parts = new HashMap<>();
		try (var zip = new ZipInputStream(new ByteArrayInputStream(content))) {
			ZipEntry entry;
			long total = 0;
			while ((entry = zip.getNextEntry()) != null) {
				String n = entry.getName();
				if (n.equals("xl/sharedStrings.xml") || n.equals("xl/worksheets/sheet1.xml")) {
					byte[] data = zip.readNBytes(50 * 1024 * 1024);
					total += data.length;
					if (total > 50L * 1024 * 1024) {
						throw new BadRequestException("Excel dosyası çok büyük");
					}
					parts.put(n, data);
				}
			}
		}
		catch (IOException ex) {
			throw new BadRequestException("Excel dosyası okunamadı");
		}
		byte[] sheet = parts.get("xl/worksheets/sheet1.xml");
		if (sheet == null) {
			throw new BadRequestException("Excel dosyasında sayfa bulunamadı");
		}
		try {
			List<String> shared = parts.containsKey("xl/sharedStrings.xml") ? sharedStrings(parts.get("xl/sharedStrings.xml"))
					: List.of();
			return sheet(sheet, shared);
		}
		catch (XMLStreamException ex) {
			throw new BadRequestException("Excel dosyası okunamadı");
		}
	}

	private static XMLStreamReader reader(byte[] xml) throws XMLStreamException {
		var factory = XMLInputFactory.newFactory();
		factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
		factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
		return factory.createXMLStreamReader(new ByteArrayInputStream(xml));
	}

	private static List<String> sharedStrings(byte[] xml) throws XMLStreamException {
		var strings = new ArrayList<String>();
		var r = reader(xml);
		StringBuilder current = null;
		while (r.hasNext()) {
			int ev = r.next();
			if (ev == XMLStreamConstants.START_ELEMENT && r.getLocalName().equals("si")) {
				current = new StringBuilder();
			}
			else if (ev == XMLStreamConstants.START_ELEMENT && r.getLocalName().equals("t") && current != null) {
				current.append(r.getElementText());
			}
			else if (ev == XMLStreamConstants.END_ELEMENT && r.getLocalName().equals("si") && current != null) {
				strings.add(current.toString());
				current = null;
			}
		}
		return strings;
	}

	private static List<List<String>> sheet(byte[] xml, List<String> shared) throws XMLStreamException {
		var rows = new ArrayList<List<String>>();
		var r = reader(xml);
		List<String> row = null;
		String ref = null;
		String type = null;
		StringBuilder value = null;
		while (r.hasNext()) {
			int ev = r.next();
			if (ev == XMLStreamConstants.START_ELEMENT) {
				switch (r.getLocalName()) {
					case "row" -> row = new ArrayList<>();
					case "c" -> {
						ref = r.getAttributeValue(null, "r");
						type = r.getAttributeValue(null, "t");
						value = new StringBuilder();
					}
					case "v", "t" -> {
						if (value != null) {
							value.append(r.getElementText());
						}
					}
					default -> {
					}
				}
			}
			else if (ev == XMLStreamConstants.END_ELEMENT) {
				if (r.getLocalName().equals("c") && row != null && value != null) {
					String text = value.toString();
					if ("s".equals(type) && !text.isEmpty()) {
						int index = Integer.parseInt(text.trim());
						text = index < shared.size() ? shared.get(index) : "";
					}
					else if (type == null || "n".equals(type)) {
						text = plainNumber(text);
					}
					int col = ref == null ? row.size() : column(ref);
					while (row.size() < col) {
						row.add("");
					}
					row.add(text);
					value = null;
				}
				else if (r.getLocalName().equals("row") && row != null) {
					rows.add(row);
					row = null;
				}
			}
		}
		return rows;
	}

	/** "5.32123456E9" -> "5321234560": phone numbers typed into Excel end up as numbers. */
	private static String plainNumber(String text) {
		try {
			return new java.math.BigDecimal(text.trim()).toPlainString();
		}
		catch (NumberFormatException ex) {
			return text;
		}
	}

	private static int column(String ref) {
		int col = 0;
		for (char c : ref.toCharArray()) {
			if (!Character.isLetter(c)) {
				break;
			}
			col = col * 26 + (Character.toUpperCase(c) - 'A' + 1);
		}
		return col - 1;
	}

	// ---- helpers

	/** UTF-8 (with or without BOM); falls back to Windows-1254 (Turkish Excel CSV). */
	static String text(byte[] content) {
		int offset = content.length >= 3 && (content[0] & 0xFF) == 0xEF && (content[1] & 0xFF) == 0xBB
				&& (content[2] & 0xFF) == 0xBF ? 3 : 0;
		ByteBuffer buffer = ByteBuffer.wrap(content, offset, content.length - offset);
		try {
			return StandardCharsets.UTF_8.newDecoder()
				.onMalformedInput(CodingErrorAction.REPORT)
				.onUnmappableCharacter(CodingErrorAction.REPORT)
				.decode(buffer)
				.toString();
		}
		catch (CharacterCodingException ex) {
			return new String(content, offset, content.length - offset, Charset.forName("windows-1254"));
		}
	}

	static byte[] read(InputStream in, long max) {
		try {
			byte[] data = in.readNBytes((int) max + 1);
			if (data.length > max) {
				throw new BadRequestException("Dosya çok büyük (en fazla 5 MB)");
			}
			return data;
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

	private static boolean blank(String s) {
		return s == null || s.isBlank();
	}

	private static String trim(String s) {
		return blank(s) ? null : s.trim().replaceAll("\\s+", " ");
	}

}
