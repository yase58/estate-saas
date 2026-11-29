package tr.com.yavuzduran.importing;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import tr.com.yavuzduran.common.BadRequestException;

/**
 * Reads WhatsApp "export chat" files (#13): the {@code .txt} alone or the {@code .zip} with media. Android
 * ({@code 28.11.2026 14:05 - Ali: …}, also {@code 28/11/2026, 14:05}) and iOS ({@code [28.11.2026 14:05:33] Ali: …})
 * layouts, Turkish and English. Dates are day-first unless that is impossible. Times are the phone's local time,
 * taken as the business time zone.
 */
final class WhatsAppChatParser {

	static final long MAX_UNZIPPED = 100L * 1024 * 1024;

	static final int MAX_MESSAGES = 50_000;

	private static final Pattern ANDROID = Pattern.compile(
			"^(\\d{1,2})[./](\\d{1,2})[./](\\d{2,4}),? (\\d{1,2}):(\\d{2})(?::(\\d{2}))?(?:\\s?([AaPp][Mm]))? - (.*)$");

	private static final Pattern IOS = Pattern.compile(
			"^\\[(\\d{1,2})[./](\\d{1,2})[./](\\d{2,4}),? (\\d{1,2}):(\\d{2})(?::(\\d{2}))?(?:\\s?([AaPp][Mm]))?\\] (.*)$");

	/** Android: "PTT-20231010-WA0001.opus (dosya ekli)"; iOS: "<ekli: 00000012-AUDIO-….opus>". */
	private static final Pattern ATTACHMENT = Pattern.compile(
			"^(?:\\u200E)?(?:<(?:ekli|attached|eklendi):\\s*([^>]+)>|(\\S+\\.[A-Za-z0-9]{2,5})\\s*\\((?:dosya ekli|file attached|ekli dosya)\\))\\s*$");

	private static final Set<String> AUDIO = Set.of("opus", "ogg", "m4a", "aac", "mp3");

	private WhatsAppChatParser() {
	}

	record Message(Instant occurredAt, String sender, String text, String attachment) {
	}

	record Chat(String title, List<Message> messages, Map<String, byte[]> audio) {

		List<String> senders() {
			var names = new LinkedHashSet<String>();
			messages.forEach(m -> names.add(m.sender()));
			return List.copyOf(names);
		}

	}

	/** Chat text limit; a long WhatsApp history is a few MB. */
	static final int MAX_TEXT = 16 * 1024 * 1024;

	/** Per voice message; WhatsApp voice notes are small, a long one is a few MB. */
	static final int MAX_AUDIO = 16 * 1024 * 1024;

	static final int MAX_ENTRIES = 5_000;

	/** Voice messages stored (and transcribed) per import; the rest stay as "[Sesli mesaj]". */
	static final int MAX_VOICE = 500;

	static Chat parse(String fileName, byte[] content, ZoneId zone) {
		return parse(fileName, content, zone, true);
	}

	/** @param withAudio false reads only the text (preview): audio entries are skipped without keeping their bytes */
	static Chat parse(String fileName, byte[] content, ZoneId zone, boolean withAudio) {
		String name = fileName == null ? "" : fileName;
		if (name.toLowerCase(Locale.ROOT).endsWith(".zip")) {
			return zip(name, content, zone, withAudio);
		}
		if (content.length > MAX_TEXT) {
			throw new BadRequestException("Sohbet metni çok büyük");
		}
		return new Chat(title(name), messages(new String(content, StandardCharsets.UTF_8), zone), Map.of());
	}

	private static Chat zip(String name, byte[] content, ZoneId zone, boolean withAudio) {
		String text = null;
		String textName = name;
		Map<String, byte[]> audio = new HashMap<>();
		long total = 0;
		int entries = 0;
		byte[] skipBuffer = new byte[64 * 1024];
		try (var zip = new ZipInputStream(new ByteArrayInputStream(content))) {
			ZipEntry entry;
			while ((entry = zip.getNextEntry()) != null) {
				if (++entries > MAX_ENTRIES) {
					throw new BadRequestException("Sohbet arşivinde çok fazla dosya var");
				}
				if (entry.isDirectory()) {
					continue;
				}
				String entryName = entry.getName().substring(entry.getName().lastIndexOf('/') + 1);
				String lower = entryName.toLowerCase(Locale.ROOT);
				String ext = lower.contains(".") ? lower.substring(lower.lastIndexOf('.') + 1) : "";
				byte[] data = null;
				if (ext.equals("txt") && text == null) {
					data = zip.readNBytes(MAX_TEXT + 1);
					if (data.length > MAX_TEXT) {
						throw new BadRequestException("Sohbet metni çok büyük");
					}
					text = new String(data, StandardCharsets.UTF_8);
					textName = entryName;
				}
				else if (withAudio && AUDIO.contains(ext) && audio.size() < MAX_VOICE) {
					data = zip.readNBytes(MAX_AUDIO + 1);
					// an oversized recording is left out (shown as a voice message label), never stored cut off
					if (data.length > 0 && data.length <= MAX_AUDIO) {
						audio.put(entryName, data);
					}
				}
				if (data != null) {
					total += data.length;
				}
				// everything else (photos, videos) is still inflated to reach the next entry: count it too
				int read;
				while ((read = zip.read(skipBuffer)) > 0) {
					total += read;
					if (total > MAX_UNZIPPED) {
						break;
					}
				}
				if (total > MAX_UNZIPPED) {
					throw new BadRequestException("Sohbet arşivi çok büyük");
				}
			}
		}
		catch (IOException | IllegalArgumentException ex) {
			throw new BadRequestException("Sohbet arşivi okunamadı");
		}
		if (text == null) {
			throw new BadRequestException("Arşivde sohbet metni (.txt) bulunamadı");
		}
		return new Chat(title(textName), messages(text, zone), audio);
	}

	/** "WhatsApp Chat with Ali Veli.txt", "WhatsApp Sohbeti - Ali Veli.txt" -> "Ali Veli". */
	static String title(String fileName) {
		String base = fileName.replaceFirst("(?i)\\.(txt|zip)$", "");
		Matcher m = Pattern.compile("(?i)^WhatsApp (?:Chat with|Chat -|Sohbeti -|ile Sohbet -|sohbeti:?)\\s*(.+)$")
			.matcher(base);
		if (m.find()) {
			return m.group(1).trim();
		}
		return base.equals("_chat") ? null : base.trim();
	}

	static List<Message> messages(String text, ZoneId zone) {
		String body = text.replace("﻿", "").replace("\r\n", "\n").replace('\r', '\n');
		var lines = body.split("\n");
		boolean monthFirst = detectMonthFirst(lines);
		var messages = new ArrayList<Message>();
		Instant at = null;
		String sender = null;
		StringBuilder current = null;
		for (String raw : lines) {
			String line = raw.replace("‎", "").replace(" ", " ");
			Matcher m = ANDROID.matcher(line);
			if (!m.matches()) {
				m = IOS.matcher(line);
			}
			if (m.matches()) {
				if (current != null) {
					messages.add(message(at, sender, current.toString()));
				}
				current = null;
				Instant time = time(m, monthFirst, zone);
				String rest = m.group(8);
				int colon = rest.indexOf(": ");
				if (time == null || colon <= 0) {
					continue; // system line: "Mesajlar uçtan uca şifrelidir", "X gruba katıldı"
				}
				at = time;
				sender = rest.substring(0, colon).trim();
				current = new StringBuilder(rest.substring(colon + 2));
				if (messages.size() >= MAX_MESSAGES) {
					throw new BadRequestException("Sohbet çok uzun (en fazla " + MAX_MESSAGES + " mesaj)");
				}
			}
			else if (current != null) {
				current.append('\n').append(line);
			}
		}
		if (current != null) {
			messages.add(message(at, sender, current.toString()));
		}
		return messages;
	}

	private static Message message(Instant at, String sender, String text) {
		String body = text.strip();
		Matcher a = ATTACHMENT.matcher(body);
		if (a.matches()) {
			String file = a.group(1) != null ? a.group(1).trim() : a.group(2).trim();
			return new Message(at, sender, null, file);
		}
		return new Message(at, sender, body, null);
	}

	/** Day-first unless a first number above 12 appears only in the second position. */
	private static boolean detectMonthFirst(String[] lines) {
		boolean firstOver12 = false;
		boolean secondOver12 = false;
		for (String line : lines) {
			Matcher m = ANDROID.matcher(line.replace("‎", ""));
			if (!m.matches()) {
				m = IOS.matcher(line.replace("‎", ""));
			}
			if (m.matches()) {
				firstOver12 |= Integer.parseInt(m.group(1)) > 12;
				secondOver12 |= Integer.parseInt(m.group(2)) > 12;
			}
		}
		return secondOver12 && !firstOver12;
	}

	private static Instant time(Matcher m, boolean monthFirst, ZoneId zone) {
		int a = Integer.parseInt(m.group(1));
		int b = Integer.parseInt(m.group(2));
		int year = Integer.parseInt(m.group(3));
		year = year < 100 ? 2000 + year : year;
		int hour = Integer.parseInt(m.group(4));
		int minute = Integer.parseInt(m.group(5));
		int second = m.group(6) == null ? 0 : Integer.parseInt(m.group(6));
		String ampm = m.group(7);
		if (ampm != null) {
			boolean pm = ampm.equalsIgnoreCase("pm");
			hour = hour % 12 + (pm ? 12 : 0);
		}
		try {
			var local = LocalDateTime.of(year, monthFirst ? a : b, monthFirst ? b : a, hour, minute, second);
			return local.atZone(zone).toInstant();
		}
		catch (java.time.DateTimeException ex) {
			return null;
		}
	}

	static boolean isAudio(String attachment) {
		String lower = attachment.toLowerCase(Locale.ROOT);
		return lower.contains(".") && AUDIO.contains(lower.substring(lower.lastIndexOf('.') + 1));
	}

}
