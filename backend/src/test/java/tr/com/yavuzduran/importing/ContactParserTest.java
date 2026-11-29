package tr.com.yavuzduran.importing;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.Test;

/** Contact files as phones, Google, Outlook and Excel produce them (#12). */
class ContactParserTest {

	@Test
	void vcardWithFoldingQuotedPrintableAndSeveralNumbers() {
		String vcf = """
				BEGIN:VCARD
				VERSION:2.1
				N;CHARSET=UTF-8;ENCODING=QUOTED-PRINTABLE:=C3=96zt=C3=BCrk;Mehmet;;;
				FN;CHARSET=UTF-8;ENCODING=QUOTED-PRINTABLE:Mehmet =C3=96zt=C3=BCrk
				TEL;HOME:0312 444 55 66
				TEL;CELL:0533 987 65 43
				END:VCARD
				BEGIN:VCARD
				VERSION:3.0
				FN:Ayşe Yıl
				 maz
				item1.TEL;TYPE=CELL:+90 532 111 22 33
				EMAIL;TYPE=INTERNET:ayse@example.com
				END:VCARD
				""";
		var rows = ContactParser.parse("rehber.vcf", vcf.getBytes(StandardCharsets.UTF_8));
		assertThat(rows).containsExactly(new ContactRow("Mehmet Öztürk", "0533 987 65 43", null),
				new ContactRow("Ayşe Yılmaz", "+90 532 111 22 33", "ayse@example.com"));
	}

	@Test
	void googleCsvWithSplitNamesAndSeveralNumbers() {
		String csv = "First Name,Middle Name,Last Name,Phone 1 - Type,Phone 1 - Value,E-mail 1 - Value\n"
				+ "Hakan,,Işık,Mobile,0532 123 45 67 ::: 0312 000 00 00,hakan@example.com\n"
				+ "\"Kaya, Ali\",,,Mobile,05321112233,\n";
		var rows = ContactParser.parse("contacts.csv", csv.getBytes(StandardCharsets.UTF_8));
		assertThat(rows).containsExactly(new ContactRow("Hakan Işık", "0532 123 45 67", "hakan@example.com"),
				new ContactRow("Kaya, Ali", "05321112233", null));
	}

	@Test
	void turkishExcelCsvWithSemicolonsAndWindows1254() {
		String csv = "Ad Soyad;Cep Telefonu;E-posta\r\nŞükrü Güneş;0544 222 33 44;\r\n";
		var rows = ContactParser.parse("liste.csv", csv.getBytes(Charset.forName("windows-1254")));
		assertThat(rows).containsExactly(new ContactRow("Şükrü Güneş", "0544 222 33 44", null));
	}

	@Test
	void xlsxFirstSheetWithSharedStringsAndNumericPhones() throws Exception {
		String shared = "<sst xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">"
				+ "<si><t>İsim</t></si><si><t>Telefon</t></si><si><t>Can Demir</t></si></sst>";
		String sheet = "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\"><sheetData>"
				+ "<row r=\"1\"><c r=\"A1\" t=\"s\"><v>0</v></c><c r=\"B1\" t=\"s\"><v>1</v></c></row>"
				+ "<row r=\"2\"><c r=\"A2\" t=\"s\"><v>2</v></c><c r=\"B2\"><v>5.321234567E9</v></c></row>"
				+ "<row r=\"3\"><c r=\"B3\" t=\"inlineStr\"><is><t>0555 000 11 22</t></is></c></row>"
				+ "</sheetData></worksheet>";
		var bytes = new ByteArrayOutputStream();
		try (var zip = new ZipOutputStream(bytes)) {
			zip.putNextEntry(new ZipEntry("xl/sharedStrings.xml"));
			zip.write(shared.getBytes(StandardCharsets.UTF_8));
			zip.putNextEntry(new ZipEntry("xl/worksheets/sheet1.xml"));
			zip.write(sheet.getBytes(StandardCharsets.UTF_8));
		}
		var rows = ContactParser.parse("kisiler.xlsx", bytes.toByteArray());
		assertThat(rows).containsExactly(new ContactRow("Can Demir", "5321234567", null),
				new ContactRow(null, "0555 000 11 22", null));
	}


	@Test
	void xlsxHostileCellsDoNotBlowUp() throws Exception {
		String sheet = "<worksheet><sheetData>"
				+ "<row r=\"1\"><c r=\"A1\" t=\"inlineStr\"><is><t>Ad</t></is></c>"
				+ "<c r=\"B1\" t=\"inlineStr\"><is><t>Telefon</t></is></c></row>"
				+ "<row r=\"2\"><c r=\"A2\" t=\"s\"><v>99</v></c><c r=\"B2\"><v>1E400000000</v></c>"
				+ "<c r=\"XFD2\"><v>1</v></c><c r=\"ZZZZZZZ2\"><v>1</v></c></row>"
				+ "<row r=\"3\"><c r=\"A3\" t=\"s\"><v>x</v></c><c r=\"B3\"><v>05321112233</v></c></row>"
				+ "</sheetData></worksheet>";
		var rows = ContactParser.xlsx(zip(Map.of("xl/worksheets/sheet1.xml", sheet)));
		assertThat(rows).hasSize(3);
		assertThat(rows.get(1)).containsExactly("", "1E400000000");
		assertThat(rows.get(2)).containsExactly("", "5321112233");
	}

	@Test
	void xlsxStopsAtTheRowLimitWhileReading() throws Exception {
		var sheet = new StringBuilder("<worksheet><sheetData>");
		for (int i = 0; i < ContactParser.MAX_ROWS + 5; i++) {
			sheet.append("<row><c t=\"inlineStr\"><is><t>x</t></is></c></row>");
		}
		sheet.append("</sheetData></worksheet>");
		byte[] file = zip(Map.of("xl/worksheets/sheet1.xml", sheet.toString()));
		org.assertj.core.api.Assertions.assertThatThrownBy(() -> ContactParser.xlsx(file))
			.isInstanceOf(tr.com.yavuzduran.common.BadRequestException.class);
	}

	@Test
	void xlsxReadsTheFirstSheetInTabOrder() throws Exception {
		String workbook = "<workbook xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\">"
				+ "<sheets><sheet name=\"Kişiler\" sheetId=\"2\" r:id=\"rId2\"/>"
				+ "<sheet name=\"Eski\" sheetId=\"1\" r:id=\"rId1\"/></sheets></workbook>";
		String rels = "<Relationships><Relationship Id=\"rId1\" Target=\"worksheets/sheet1.xml\"/>"
				+ "<Relationship Id=\"rId2\" Target=\"worksheets/sheet2.xml\"/></Relationships>";
		String old = "<worksheet><sheetData><row><c t=\"inlineStr\"><is><t>eski</t></is></c></row></sheetData></worksheet>";
		String current = "<worksheet><sheetData><row><c t=\"inlineStr\"><is><t>yeni</t></is></c></row></sheetData></worksheet>";
		var rows = ContactParser.xlsx(zip(Map.of("xl/workbook.xml", workbook, "xl/_rels/workbook.xml.rels", rels,
				"xl/worksheets/sheet1.xml", old, "xl/worksheets/sheet2.xml", current)));
		assertThat(rows).containsExactly(java.util.List.of("yeni"));
	}

	@Test
	void numbersAndColumnRefs() {
		assertThat(ContactParser.plainNumber("5.321234567E9")).isEqualTo("5321234567");
		assertThat(ContactParser.plainNumber("1E-400000000")).isEqualTo("1E-400000000");
		assertThat(ContactParser.column("C7")).isEqualTo(2);
		assertThat(ContactParser.column("AA1")).isEqualTo(26);
		assertThat(ContactParser.column("ABCD1")).isEqualTo(-1);
	}

	private static byte[] zip(Map<String, String> parts) throws Exception {
		var bytes = new ByteArrayOutputStream();
		try (var zip = new ZipOutputStream(bytes)) {
			for (var e : parts.entrySet()) {
				zip.putNextEntry(new ZipEntry(e.getKey()));
				zip.write(e.getValue().getBytes(StandardCharsets.UTF_8));
			}
		}
		return bytes.toByteArray();
	}

}
