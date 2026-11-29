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
import tr.com.yavuzduran.common.BadRequestException;
import tr.com.yavuzduran.tenant.TenantContext;
import tr.com.yavuzduran.tenant.TenantService;

/**
 * Files on the local storage volume, always below {@code {storage-dir}/{tenant_id}/} of the current tenant
 * (ADR-0003). Callers work with paths relative to the storage root, as stored in the database.
 */
@Component
public class FileStorage {

	private final Path root;

	private final TenantService tenants;

	public FileStorage(AppProperties properties, TenantService tenants) {
		this.root = properties.storageDir().toAbsolutePath().normalize();
		this.tenants = tenants;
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
				checkQuota(tenant, Files.size(temp));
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

	/** Bytes the office's files take on disk (#15). */
	public long usedBytes(UUID tenant) {
		Path dir = root.resolve(tenant.toString());
		if (!Files.isDirectory(dir)) {
			return 0;
		}
		long[] total = { 0 };
		try {
			// files that vanish mid-walk (temp files of parallel uploads) are skipped, never an error
			Files.walkFileTree(dir, new java.nio.file.SimpleFileVisitor<>() {
				@Override
				public java.nio.file.FileVisitResult visitFile(Path file,
						java.nio.file.attribute.BasicFileAttributes attrs) {
					total[0] += attrs.size();
					return java.nio.file.FileVisitResult.CONTINUE;
				}

				@Override
				public java.nio.file.FileVisitResult visitFileFailed(Path file, IOException ex) {
					return java.nio.file.FileVisitResult.CONTINUE;
				}
			});
		}
		catch (IOException ex) {
			throw new UncheckedIOException("Could not measure storage of " + tenant, ex);
		}
		return total[0];
	}

	/** The new file (already counted on disk as a temp file) must fit in the plan's storage. */
	private void checkQuota(UUID tenant, long size) {
		Integer maxMb = tenants.current().getMaxStorageMb();
		if (maxMb != null && usedBytes(tenant) > maxMb * 1024L * 1024L) {
			throw new BadRequestException("Ofisin depolama alanı doldu (" + maxMb + " MB). Eski dosyaları silin ya da paketi yükseltin.");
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
