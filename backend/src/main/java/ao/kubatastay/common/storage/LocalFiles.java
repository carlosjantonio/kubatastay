package ao.kubatastay.common.storage;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/** Files in one folder on the server, by key. Keys that point outside the folder are refused. */
public class LocalFiles {

	private final Path root;

	public LocalFiles(Path root) {
		this.root = root.toAbsolutePath().normalize();
	}

	public void save(String key, byte[] bytes) throws IOException {
		Path target = resolve(key);
		Files.createDirectories(target.getParent());
		Files.write(target, bytes);
	}

	public InputStream open(String key) throws IOException {
		return Files.newInputStream(resolve(key));
	}

	public void delete(String key) throws IOException {
		Files.deleteIfExists(resolve(key));
	}

	private Path resolve(String key) {
		Path path = root.resolve(key).normalize();
		if (!path.startsWith(root)) {
			throw new IllegalArgumentException("Invalid file key");
		}
		return path;
	}

}
