package tr.com.yavuzduran.reporting;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** A header and rows of text, written as CSV (Turkish Excel friendly) or as a minimal XLSX workbook. */
record Table(String sheetName, List<String> header, List<List<String>> rows) {

	/** UTF-8 with BOM and semicolons: what Excel with Turkish settings opens correctly by double click. */
	byte[] csv() {
		var out = new StringBuilder("﻿");
		line(out, header);
		rows.forEach(r -> line(out, r));
		return out.toString().getBytes(StandardCharsets.UTF_8);
	}

	private static void line(StringBuilder out, List<String> cells) {
		for (int i = 0; i < cells.size(); i++) {
			if (i > 0) {
				out.append(';');
			}
			out.append(csvCell(cells.get(i)));
		}
		out.append("\r\n");
	}

	static String csvCell(String value) {
		String v = value == null ? "" : value;
		// a leading =, +, - or @ would run as a formula in Excel (CSV injection)
		String lead = v.stripLeading();
		if (!lead.isEmpty() && "=+-@\t\r\n".indexOf(lead.charAt(0)) >= 0 && !v.matches("^[+-]?\\d[\\d.,]*$")) {
			v = "'" + v;
		}
		if (v.contains(";") || v.contains("\"") || v.contains("\n") || v.contains("\r") || !v.equals(v.strip())) {
			v = "\"" + v.replace("\"", "\"\"") + "\"";
		}
		return v;
	}

	/** One sheet, inline strings only (no formulas are ever written, so nothing in a cell runs). */
	byte[] xlsx() {
		var bytes = new ByteArrayOutputStream();
		try (var zip = new ZipOutputStream(bytes)) {
			put(zip, "[Content_Types].xml", """
					<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
					<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">\
					<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>\
					<Default Extension="xml" ContentType="application/xml"/>\
					<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>\
					<Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>\
					</Types>""");
			put(zip, "_rels/.rels", """
					<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
					<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">\
					<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>\
					</Relationships>""");
			put(zip, "xl/workbook.xml", """
					<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
					<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" \
					xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">\
					<sheets><sheet name="%s" sheetId="1" r:id="rId1"/></sheets></workbook>""".formatted(xml(sheetName)));
			put(zip, "xl/_rels/workbook.xml.rels", """
					<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
					<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">\
					<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>\
					</Relationships>""");
			var sheet = new StringBuilder("""
					<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
					<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""");
			row(sheet, header);
			rows.forEach(r -> row(sheet, r));
			sheet.append("</sheetData></worksheet>");
			put(zip, "xl/worksheets/sheet1.xml", sheet.toString());
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
		return bytes.toByteArray();
	}

	private static void row(StringBuilder sheet, List<String> cells) {
		sheet.append("<row>");
		for (String c : cells) {
			sheet.append("<c t=\"inlineStr\"><is><t xml:space=\"preserve\">").append(xml(c)).append("</t></is></c>");
		}
		sheet.append("</row>");
	}

	private static void put(ZipOutputStream zip, String name, String content) throws IOException {
		zip.putNextEntry(new ZipEntry(name));
		zip.write(content.getBytes(StandardCharsets.UTF_8));
		zip.closeEntry();
	}

	static String xml(String s) {
		if (s == null) {
			return "";
		}
		var out = new StringBuilder();
		char[] chars = s.toCharArray();
		for (int i = 0; i < chars.length; i++) {
			char c = chars[i];
			if (c == 0xFFFE || c == 0xFFFF) {
				continue;
			}
			if (Character.isHighSurrogate(c) && i + 1 < chars.length && Character.isLowSurrogate(chars[i + 1])) {
				out.append(c).append(chars[++i]);
				continue;
			}
			if (Character.isSurrogate(c)) {
				continue;
			}
			switch (c) {
				case '&' -> out.append("&amp;");
				case '<' -> out.append("&lt;");
				case '>' -> out.append("&gt;");
				case '"' -> out.append("&quot;");
				default -> {
					// characters XML 1.0 does not allow are dropped
					if (c >= 0x20 || c == '\t' || c == '\n' || c == '\r') {
						out.append(c);
					}
				}
			}
		}
		return out.toString();
	}

}
