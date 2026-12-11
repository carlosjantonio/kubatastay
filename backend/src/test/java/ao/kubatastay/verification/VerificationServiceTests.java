package ao.kubatastay.verification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import ao.kubatastay.common.web.ApiException;
import ao.kubatastay.notification.Notices;
import ao.kubatastay.property.Fixtures;
import ao.kubatastay.verification.Verification.Document;
import ao.kubatastay.verification.Verification.IdType;
import ao.kubatastay.verification.Verification.Status;

/** The owner's documents, with a temporary folder and a mocked repository; no database. */
class VerificationServiceTests {

	static final Instant NOW = Instant.parse("2027-01-20T09:00:00Z");

	@TempDir
	Path folder;

	final VerificationRepository verifications = mock();

	final Notices notices = mock();

	final UUID owner = UUID.randomUUID();

	final UUID admin = UUID.randomUUID();

	final MockMultipartFile photo = new MockMultipartFile("id", "bi.jpg", "image/jpeg", Fixtures.JPEG);

	final MockMultipartFile pdf = new MockMultipartFile("proof", "c.pdf", "application/pdf", "%PDF-1.7 contrato".getBytes());

	VerificationService service;

	@BeforeEach
	void setUp() {
		service = new VerificationService(verifications, notices, Clock.fixed(NOW, ZoneOffset.UTC), folder);
	}

	private long storedFiles() throws Exception {
		try (Stream<Path> all = Files.walk(folder)) {
			return all.filter(Files::isRegularFile).count();
		}
	}

	private void stored(Status status, String idKey, String proofKey) {
		when(verifications.find(owner)).thenReturn(Optional.of(new Verification(owner, "Ana", "ana@example.ao", "+244923000002",
				status, IdType.BI, idKey, "image/jpeg", proofKey, "application/pdf", null, NOW)));
	}

	private static void refused(String code, ThrowingCallable step) {
		assertThatThrownBy(step).isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getCode()).isEqualTo(code));
	}

	@Test
	void keepsBothFilesOutOfThePhotoFolderWithNamesOfItsOwn() throws Exception {
		when(verifications.submit(any(), any(), any(), any(), any())).thenReturn(true);
		service.submit(owner, IdType.BI, photo, pdf);
		assertThat(storedFiles()).isEqualTo(2);
		verify(verifications).submit(any(), any(),
				org.mockito.ArgumentMatchers.argThat(f -> f.contentType().equals("image/jpeg") && !f.key().contains("bi.jpg")),
				org.mockito.ArgumentMatchers.argThat(f -> f.contentType().equals("application/pdf") && f.key().endsWith(".pdf")),
				any());
	}

	@Test
	void acceptsAPdfWithAFewBytesBeforeItsMarkerButNotOneFarIntoTheFile() throws Exception {
		when(verifications.submit(any(), any(), any(), any(), any())).thenReturn(true);
		service.submit(owner, IdType.BI, new MockMultipartFile("id", "\n\u00b6%PDF-1.5 bilhete".getBytes()), pdf);
		assertThat(storedFiles()).isEqualTo(2);
		var late = new MockMultipartFile("proof", (" ".repeat(1024) + "%PDF-1.5").getBytes());
		refused("verification.file.type", () -> service.submit(owner, IdType.BI, photo, late));
	}

	@Test
	void refusesOtherFilesAndASecondRequestWithoutStoringAnything() throws Exception {
		var page = new MockMultipartFile("proof", "x.pdf", "application/pdf", "<html>".getBytes());
		refused("verification.file.type", () -> service.submit(owner, IdType.BI, photo, page));
		when(verifications.submit(any(), any(), any(), any(), any())).thenReturn(false);
		refused("verification.alreadySent", () -> service.submit(owner, IdType.BI, photo, pdf));
		assertThat(storedFiles()).isZero();
	}

	@Test
	void rejectingDeletesTheFilesAndTellsTheOwnerWhy() throws Exception {
		Files.createDirectories(folder.resolve("a"));
		Files.write(folder.resolve("a/id.jpg"), Fixtures.JPEG);
		Files.write(folder.resolve("a/proof.pdf"), pdf.getBytes());
		stored(Status.PENDING, "a/id.jpg", "a/proof.pdf");
		when(verifications.reject(owner, admin, "Foto desfocada", NOW)).thenReturn(true);

		service.reject(admin, owner, " Foto desfocada ");

		assertThat(storedFiles()).isZero();
		verify(notices).send(owner, "verification.rejected", "/host/verification", "Foto desfocada");
	}

	@Test
	void onlyWaitingDocumentsAreDecidedAndOnlyApprovedOwnersAreVerified() {
		stored(Status.APPROVED, "a/id.jpg", "a/proof.pdf");
		assertThat(service.isVerified(owner)).isTrue();
		refused("verification.notPending", () -> service.approve(admin, owner));
		refused("verification.notPending", () -> service.reject(admin, owner, "x"));
		verify(notices, never()).send(any(), any(), any(), any());
		stored(Status.PENDING, "a/id.jpg", "a/proof.pdf");
		assertThat(service.isVerified(owner)).isFalse();
	}

	@Test
	void deletedFilesAreNotFound() {
		stored(Status.REJECTED, null, null);
		refused("verification.notFound", () -> service.open(admin, owner, Document.ID));
		refused("verification.notFound", () -> service.open(admin, UUID.randomUUID(), Document.PROOF));
	}

}
