package ao.kubatastay.property;

import java.io.IOException;
import java.io.InputStream;

/** Where listing photos are kept. Local disk for now; S3-compatible storage later. */
public interface PhotoStorage {

	void save(String key, byte[] bytes) throws IOException;

	InputStream open(String key) throws IOException;

	void delete(String key) throws IOException;

}
