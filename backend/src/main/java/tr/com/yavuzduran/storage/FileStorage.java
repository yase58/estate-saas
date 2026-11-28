package tr.com.yavuzduran.storage;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

import org.springframework.stereotype.Component;

import tr.com.yavuzduran.common.AppProperties;
import tr.com.yavuzduran.tenant.TenantContext;

/**
 * Files on the local storage volume, always below {@code {storage-dir}/{tenant_id}/} of the current tenant
 * (ADR-0003). Callers work with paths relative to the storage root, as stored in the database.
 */
@Component
public class FileStorage {

	private final Path root;

	public FileStorage(AppProperties properties) {
		this.root = properties.storageDir().toAbsolutePath().normalize();
	}

	/** Stores a stream as {@code {tenant}/{folder}/{name}} and returns that relative path. */
	public String save(String folder, String name, InputStream content) {
		UUID tenant = TenantContext.require();
		String relative = tenant + "/" + folder + "/" + name;
		Path target = resolve(relative);
		try {
			Files.createDirectories(target.getParent());
			Path temp = Files.createTempFile(target.getParent(), ".upload-", ".tmp");
			try {
				Files.copy(content, temp, StandardCopyOption.REPLACE_EXISTING);
				Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
			}
			finally {
				Files.deleteIfExists(temp);
			}
			return relative;
		}
		catch (IOException ex) {
			throw new UncheckedIOException("Could not store " + relative, ex);
		}
	}

	/** Absolute path of a stored file of the current tenant; rejects paths of other tenants or outside the root. */
	public Path resolve(String relative) {
		Path tenantRoot = root.resolve(TenantContext.require().toString()).normalize();
		Path path = root.resolve(relative).normalize();
		if (!path.startsWith(tenantRoot)) {
			throw new IllegalStateException("Path outside the current tenant's storage: " + relative);
		}
		return path;
	}

	public boolean delete(String relative) {
		try {
			return Files.deleteIfExists(resolve(relative));
		}
		catch (IOException ex) {
			throw new UncheckedIOException("Could not delete " + relative, ex);
		}
	}

}
