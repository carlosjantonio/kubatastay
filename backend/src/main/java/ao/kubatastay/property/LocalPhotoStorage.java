package ao.kubatastay.property;

import java.nio.file.Path;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import ao.kubatastay.common.storage.LocalFiles;

/** Keeps photos in a folder on the server (kubatastay.photos.dir). */
@Component
class LocalPhotoStorage extends LocalFiles implements PhotoStorage {

	LocalPhotoStorage(@Value("${kubatastay.photos.dir}") Path root) {
		super(root);
	}

}
