package tr.com.yavuzduran.importing;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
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

}
