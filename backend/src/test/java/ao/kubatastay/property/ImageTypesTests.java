package ao.kubatastay.property;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

class ImageTypesTests {

	@Test
	void recognisesJpegPngAndWebp() {
		assertThat(ImageTypes.detect(Fixtures.JPEG)).get().extracting(ImageTypes.ImageType::contentType).isEqualTo("image/jpeg");
		assertThat(ImageTypes.detect(Fixtures.PNG)).get().extracting(ImageTypes.ImageType::contentType).isEqualTo("image/png");
		assertThat(ImageTypes.detect(Fixtures.WEBP)).get().extracting(ImageTypes.ImageType::contentType).isEqualTo("image/webp");
	}

	@Test
	void rejectsOtherFilesWhateverTheirName() {
		assertThat(ImageTypes.detect("<svg onload=alert(1)>".getBytes(StandardCharsets.UTF_8))).isEmpty();
		assertThat(ImageTypes.detect("%PDF-1.7".getBytes(StandardCharsets.UTF_8))).isEmpty();
		assertThat(ImageTypes.detect(new byte[0])).isEmpty();
	}

}
