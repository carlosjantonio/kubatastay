package ao.kubatastay.property;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Keeps photos in a folder on the server (kubatastay.photos.dir). */
@Component
class LocalPhotoStorage implements PhotoStorage {

	private final Path root;

	LocalPhotoStorage(@Value("${kubatastay.photos.dir}") Path root) {
		this.root = root.toAbsolutePath().normalize();
	}

	@Override
	public void save(String key, byte[] bytes) throws IOException {
		Path target = resolve(key);
		Files.createDirectories(target.getParent());
		Files.write(target, bytes);
	}

	@Override
	public InputStream open(String key) throws IOException {
		return Files.newInputStream(resolve(key));
	}

	@Override
	public void delete(String key) throws IOException {
		Files.deleteIfExists(resolve(key));
	}

	private Path resolve(String key) {
		Path path = root.resolve(key).normalize();
		if (!path.startsWith(root)) {
			throw new IllegalArgumentException("Invalid photo key");
		}
		return path;
	}

}
