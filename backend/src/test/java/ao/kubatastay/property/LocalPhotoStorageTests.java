package ao.kubatastay.property;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Uses a temporary folder; no database. */
class LocalPhotoStorageTests {

	@TempDir
	Path dir;

	@Test
	void savesReadsAndDeletes() throws Exception {
		var storage = new LocalPhotoStorage(dir);
		storage.save("p1/a.jpg", Fixtures.JPEG);

		try (InputStream in = storage.open("p1/a.jpg")) {
			assertThat(in.readAllBytes()).isEqualTo(Fixtures.JPEG);
		}
		storage.delete("p1/a.jpg");
		assertThat(Files.exists(dir.resolve("p1/a.jpg"))).isFalse();
	}

	@Test
	void keysCannotEscapeTheFolder() {
		var storage = new LocalPhotoStorage(dir);
		assertThatThrownBy(() -> storage.save("../evil.jpg", Fixtures.JPEG)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> storage.open("/etc/passwd")).isInstanceOf(IllegalArgumentException.class);
	}

}
