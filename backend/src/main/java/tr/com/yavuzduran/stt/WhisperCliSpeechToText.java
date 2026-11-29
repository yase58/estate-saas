package tr.com.yavuzduran.stt;

import java.io.IOException;
import java.io.InputStream;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/**
 * Runs ffmpeg (any input -> 16 kHz mono WAV) and the whisper.cpp CLI as child processes. Separate processes keep
 * a native crash or the model's memory out of the JVM, and are killed on timeout.
 */
@Component
class WhisperCliSpeechToText implements SpeechToText {

	private static final Logger log = LoggerFactory.getLogger(WhisperCliSpeechToText.class);

	private final SttProperties settings;

	private final Semaphore slots;

	WhisperCliSpeechToText(SttProperties settings) {
		this.settings = settings;
		this.slots = new Semaphore(Math.max(1, settings.maxConcurrent()), true);
	}

	/**
	 * Container format per accepted media type. ffmpeg is never allowed to guess the format from the content: a
	 * crafted upload (e.g. an HLS playlist) could otherwise make it read other files on the server.
	 */
	private static final java.util.Map<String, String> DEMUXERS = java.util.Map.of("audio/webm", "matroska",
			"video/webm", "matroska", "audio/ogg", "ogg", "audio/mp4", "mov", "audio/x-m4a", "mov", "audio/aac", "aac",
			"audio/mpeg", "mp3", "audio/wav", "wav", "audio/x-wav", "wav");

	@Override
	public Transcript transcribe(Path audio, String contentType) {
		String demuxer = DEMUXERS.get(contentType);
		if (demuxer == null) {
			throw new TranscriptionException("Unsupported audio type " + contentType);
		}
		Path work = null;
		try {
			slots.acquire();
			try {
				Path model = ensureModel();
				work = Files.createTempDirectory("stt-");
				Path wav = work.resolve("input.wav");
				run(List.of(settings.ffmpegBinary(), "-nostdin", "-loglevel", "error", "-y", "-protocol_whitelist",
						"file", "-f", demuxer, "-i", audio.toString(), "-map", "0:a:0", "-vn",
						"-ar", "16000", "-ac", "1", "-c:a", "pcm_s16le", wav.toString()), work, "ffmpeg");
				run(List.of(settings.whisperBinary(), "-m", model.toString(), "-l", settings.language(), "-t",
						String.valueOf(settings.threads()), "-nt", "-np", "-otxt", "-of",
						work.resolve("out").toString(), "-f", wav.toString()), work, "whisper");
				// 16 kHz mono 16-bit PCM: 32000 bytes per second after the 44-byte header
				long seconds = Math.max(1, (Files.size(wav) - 44 + 31_999) / 32_000);
				return new Transcript(clean(Files.readString(work.resolve("out.txt"), StandardCharsets.UTF_8)), seconds);
			}
			finally {
				slots.release();
			}
		}
		catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
			throw new TranscriptionException("Transcription interrupted", ex);
		}
		catch (IOException ex) {
			throw new TranscriptionException("Transcription failed: " + ex.getMessage(), ex);
		}
		finally {
			deleteRecursively(work);
		}
	}

	/** whisper writes one line per segment; join them into readable text. */
	static String clean(String raw) {
		return raw.lines().map(String::strip).filter(l -> !l.isEmpty()).reduce((a, b) -> a + " " + b).orElse("");
	}

	private void run(List<String> command, Path workDir, String name) throws IOException, InterruptedException {
		Process process = new ProcessBuilder(new ArrayList<>(command)).directory(workDir.toFile())
			.redirectErrorStream(true)
			.redirectOutput(workDir.resolve(name + ".log").toFile())
			.start();
		if (!process.waitFor(settings.timeout().toMillis(), TimeUnit.MILLISECONDS)) {
			process.destroyForcibly();
			throw new TranscriptionException(name + " timed out after " + settings.timeout());
		}
		if (process.exitValue() != 0) {
			String output = tail(workDir.resolve(name + ".log"));
			throw new TranscriptionException(name + " exited with " + process.exitValue() + ": " + output);
		}
	}

	private synchronized Path ensureModel() throws IOException, InterruptedException {
		Path model = settings.modelPath().toAbsolutePath();
		if (Files.isRegularFile(model)) {
			return model;
		}
		if (settings.modelUrl() == null) {
			throw new TranscriptionException("Speech-to-text model not found: " + model);
		}
		log.info("Downloading speech-to-text model {} to {}", settings.modelUrl(), model);
		Files.createDirectories(model.getParent());
		Path partial = model.resolveSibling(model.getFileName() + ".part");
		try (HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build()) {
			HttpResponse<InputStream> response = http.send(HttpRequest.newBuilder(settings.modelUrl()).build(),
					HttpResponse.BodyHandlers.ofInputStream());
			if (response.statusCode() != 200) {
				throw new TranscriptionException("Model download failed with HTTP " + response.statusCode());
			}
			try (InputStream body = response.body()) {
				Files.copy(body, partial, StandardCopyOption.REPLACE_EXISTING);
			}
		}
		Files.move(partial, model, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
		log.info("Speech-to-text model ready ({} MB)", Files.size(model) / 1_000_000);
		return model;
	}

	private static String tail(Path file) {
		try {
			List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
			return String.join(" | ", lines.subList(Math.max(0, lines.size() - 5), lines.size()));
		}
		catch (IOException ex) {
			return "(no output)";
		}
	}

	private static void deleteRecursively(Path dir) {
		if (dir == null) {
			return;
		}
		try (Stream<Path> paths = Files.walk(dir)) {
			paths.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
		}
		catch (IOException ex) {
			log.warn("Could not clean up {}", dir, ex);
		}
	}

}
