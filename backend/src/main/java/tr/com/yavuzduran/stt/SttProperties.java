package tr.com.yavuzduran.stt;

import java.net.URI;
import java.nio.file.Path;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Local speech-to-text (whisper.cpp CLI + ffmpeg, ADR-0002/0007).
 *
 * @param modelPath     GGML model file; downloaded from {@code modelUrl} on first use when missing
 * @param modelUrl      where to fetch the model if it is missing (empty: never download)
 * @param maxConcurrent transcriptions running at the same time (each one uses {@code threads} cores)
 */
@ConfigurationProperties("app.stt")
public record SttProperties(
		@DefaultValue("./models/ggml-large-v3-turbo-q5_0.bin") Path modelPath,
		URI modelUrl,
		@DefaultValue("whisper-cli") String whisperBinary,
		@DefaultValue("ffmpeg") String ffmpegBinary,
		@DefaultValue("tr") String language,
		@DefaultValue("4") int threads,
		@DefaultValue("1") int maxConcurrent,
		@DefaultValue("20m") Duration timeout) {
}
