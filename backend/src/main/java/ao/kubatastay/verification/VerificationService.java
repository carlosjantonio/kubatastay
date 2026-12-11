package ao.kubatastay.verification;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import ao.kubatastay.common.storage.LocalFiles;
import ao.kubatastay.common.web.ApiException;
import ao.kubatastay.notification.Notices;
import ao.kubatastay.property.HostVerifications;
import ao.kubatastay.property.ImageTypes;
import ao.kubatastay.property.ImageTypes.ImageType;
import ao.kubatastay.verification.Verification.Document;
import ao.kubatastay.verification.Verification.IdType;
import ao.kubatastay.verification.Verification.Status;
import ao.kubatastay.verification.VerificationRepository.StoredFile;

/**
 * Owners send an identity document and proof that they may rent the place out;
 * an admin checks both once. The files are only ever served to admins.
 */
@Service
public class VerificationService implements HostVerifications {

	static final long MAX_BYTES = 10L * 1024 * 1024;

	private static final Logger log = LoggerFactory.getLogger(VerificationService.class);

	private final VerificationRepository verifications;

	private final LocalFiles files;

	private final Notices notices;

	private final Clock clock;

	@Autowired
	VerificationService(VerificationRepository verifications, Notices notices, Clock clock,
			@Value("${kubatastay.documents.dir}") Path folder) {
		this.verifications = verifications;
		this.files = new LocalFiles(folder);
		this.notices = notices;
		this.clock = clock;
	}

	@Override
	@Transactional(readOnly = true)
	public boolean isVerified(UUID ownerId) {
		return verifications.find(ownerId).filter(v -> v.status() == Status.APPROVED).isPresent();
	}

	@Transactional(readOnly = true)
	public VerificationResponse get(UUID ownerId) {
		return verifications.find(ownerId)
			.map(v -> new VerificationResponse(v.status(), v.rejectionReason(), v.submittedAt()))
			.orElse(new VerificationResponse(null, null, null));
	}

	@Transactional
	public VerificationResponse submit(UUID ownerId, IdType idType, MultipartFile id, MultipartFile proof) {
		byte[] idBytes = read(id);
		byte[] proofBytes = read(proof);
		StoredFile idFile = describe(ownerId, idBytes);
		StoredFile proofFile = describe(ownerId, proofBytes);
		if (!verifications.submit(ownerId, idType, idFile, proofFile, clock.instant())) {
			throw ApiException.conflict("verification.alreadySent", "Documents were already sent");
		}
		try {
			files.save(idFile.key(), idBytes);
			files.save(proofFile.key(), proofBytes);
		}
		catch (IOException ex) {
			deleteQuietly(idFile.key());
			deleteQuietly(proofFile.key());
			throw new UncheckedIOException("Could not store documents", ex);
		}
		return get(ownerId);
	}

	private static byte[] read(MultipartFile file) {
		if (file.getSize() > MAX_BYTES) {
			throw ApiException.badRequest("verification.file.tooLarge", "Documents can be at most 10 MB");
		}
		try {
			return file.getBytes();
		}
		catch (IOException ex) {
			throw new UncheckedIOException(ex);
		}
	}

	private static StoredFile describe(UUID ownerId, byte[] bytes) {
		ImageType type = ImageTypes.detect(bytes)
			.or(() -> isPdf(bytes) ? Optional.of(new ImageType("application/pdf", "pdf")) : Optional.empty())
			.orElseThrow(() -> ApiException.badRequest("verification.file.type", "Use a PDF or a JPEG, PNG or WebP image"));
		return new StoredFile(ownerId + "/" + UUID.randomUUID() + "." + type.extension(), type.contentType());
	}

	/** Some programs write a few bytes before the marker. PDF readers look for it in the first 1024 bytes, and so do we. */
	private static boolean isPdf(byte[] bytes) {
		return new String(bytes, 0, Math.min(bytes.length, 1024), StandardCharsets.ISO_8859_1).contains("%PDF-");
	}

	// Admin

	@Transactional(readOnly = true)
	public List<VerificationResponse.ForAdmin> list(Status status) {
		return verifications.findByStatus(status).stream().map(VerificationResponse.ForAdmin::from).toList();
	}

	public record OpenDocument(String contentType, InputStream content) {
	}

	@Transactional(readOnly = true)
	public OpenDocument open(UUID adminId, UUID ownerId, Document document) {
		Verification v = verifications.find(ownerId).orElseThrow(VerificationService::notFound);
		String key = document == Document.ID ? v.idKey() : v.proofKey();
		if (key == null) {
			throw notFound();
		}
		// Who looked at someone's identity document should be on record
		log.info("Admin {} opened the {} document of owner {}", adminId, document, ownerId);
		try {
			return new OpenDocument(document == Document.ID ? v.idContentType() : v.proofContentType(), files.open(key));
		}
		catch (IOException ex) {
			log.warn("Document {} of owner {} is in the database but not in storage", document, ownerId);
			throw notFound();
		}
	}

	@Transactional
	public void approve(UUID adminId, UUID ownerId) {
		if (!verifications.approve(ownerId, adminId, clock.instant())) {
			throw notPending();
		}
		notices.send(ownerId, "verification.approved", "/host");
	}

	@Transactional
	public void reject(UUID adminId, UUID ownerId, String reason) {
		Verification v = verifications.find(ownerId).orElseThrow(VerificationService::notFound);
		if (!verifications.reject(ownerId, adminId, reason.strip(), clock.instant())) {
			throw notPending();
		}
		// The owner sends new ones, so there is no reason to keep these
		deleteQuietly(v.idKey());
		deleteQuietly(v.proofKey());
		notices.send(ownerId, "verification.rejected", "/host/verification", reason.strip());
	}

	private void deleteQuietly(String key) {
		try {
			files.delete(key);
		}
		catch (IOException ex) {
			log.warn("Could not delete document {}", key, ex);
		}
	}

	private static ApiException notPending() {
		return ApiException.conflict("verification.notPending", "There are no documents waiting for a decision");
	}

	private static ApiException notFound() {
		return new ApiException(HttpStatus.NOT_FOUND, "verification.notFound", "Documents not found");
	}

}
