package tr.com.yavuzduran.storage;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.SequenceInputStream;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import tr.com.yavuzduran.common.BadRequestException;

/**
 * Stores gallery pictures (listings; projects use the same rules): JPEG/PNG/WebP recognised by content, at most
 * 15 MB, removed again if the surrounding transaction rolls back.
 */
@Component
public class ImageUploads {

	public static final long MAX_BYTES = 15L * 1024 * 1024;

	private final FileStorage storage;

	ImageUploads(FileStorage storage) {
		this.storage = storage;
	}

	/** Must run inside a transaction. */
	public Stored store(String folder, UUID imageId, long size, InputStream content) {
		if (size <= 0 || size > MAX_BYTES) {
			throw new BadRequestException("Görsel boş ya da çok büyük (en fazla 15 MB)");
		}
		byte[] header;
		try {
			header = content.readNBytes(ImageFormat.HEADER_LENGTH);
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
		ImageFormat format = ImageFormat.detect(header)
			.orElseThrow(() -> new BadRequestException("Yalnızca JPEG, PNG ya da WebP görseller yüklenebilir"));
		String path = storage.save(folder, imageId + "." + format.extension(),
				new SequenceInputStream(new ByteArrayInputStream(header), content));
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCompletion(int status) {
				if (status == STATUS_ROLLED_BACK) {
					storage.delete(path);
				}
			}
		});
		return new Stored(path, format.contentType());
	}

	/** Deletes files once the transaction that removed their rows has committed. */
	public void deleteAfterCommit(List<String> paths) {
		if (paths.isEmpty()) {
			return;
		}
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCommit() {
				for (String path : paths) {
					try {
						storage.delete(path);
					}
					catch (RuntimeException ignored) {
						// a leftover file is harmless, a dangling row is not
					}
				}
			}
		});
	}

	public record Stored(String path, String contentType) {
	}

}
