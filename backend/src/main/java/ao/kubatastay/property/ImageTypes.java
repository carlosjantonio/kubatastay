package ao.kubatastay.property;

import java.util.Optional;

/** Detects JPEG, PNG and WebP from the file's first bytes, not from its name or the browser's claim. */
public final class ImageTypes {

	private ImageTypes() {
	}

	public record ImageType(String contentType, String extension) {
	}

	public static Optional<ImageType> detect(byte[] b) {
		if (b.length >= 3 && (b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) {
			return Optional.of(new ImageType("image/jpeg", "jpg"));
		}
		if (b.length >= 8 && (b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') {
			return Optional.of(new ImageType("image/png", "png"));
		}
		if (b.length >= 12 && b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F' && b[8] == 'W' && b[9] == 'E'
				&& b[10] == 'B' && b[11] == 'P') {
			return Optional.of(new ImageType("image/webp", "webp"));
		}
		return Optional.empty();
	}

}
