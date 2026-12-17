package ao.kubatastay.user;

import java.time.Instant;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

@Entity
@Table(name = "users")
public class User {

	@Id
	private UUID id;

	@Column(name = "full_name", nullable = false)
	private String fullName;

	@Column(nullable = false)
	private String email;

	@Column(nullable = false)
	private String phone;

	@Column(name = "password_hash", nullable = false)
	private String passwordHash;

	@Column(name = "phone_verified", nullable = false)
	private boolean phoneVerified;

	@Column(nullable = false)
	private String locale;

	@ElementCollection(fetch = FetchType.EAGER)
	@CollectionTable(name = "user_roles", joinColumns = @JoinColumn(name = "user_id"))
	@Column(name = "role")
	@Enumerated(EnumType.STRING)
	private Set<Role> roles = EnumSet.noneOf(Role.class);

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected User() {
	}

	public User(String fullName, String email, String phone, String passwordHash, Set<Role> roles) {
		this.id = UUID.randomUUID();
		this.fullName = fullName;
		this.email = email;
		this.phone = phone;
		this.passwordHash = passwordHash;
		this.locale = "pt-AO";
		this.roles = EnumSet.copyOf(roles);
		this.createdAt = Instant.now();
		this.updatedAt = this.createdAt;
	}

	@PreUpdate
	void touch() {
		this.updatedAt = Instant.now();
	}

	public void markPhoneVerified() {
		this.phoneVerified = true;
	}

	public void changeFullName(String fullName) {
		this.fullName = fullName;
	}

	public void changeLocale(String locale) {
		this.locale = locale;
	}

	public void changeEmail(String email) {
		this.email = email;
	}

	/** A new number has to be confirmed by SMS again. */
	public void changePhone(String phone) {
		if (!phone.equals(this.phone)) {
			this.phone = phone;
			this.phoneVerified = false;
		}
	}

	public void changePasswordHash(String passwordHash) {
		this.passwordHash = passwordHash;
	}

	public void addRole(Role role) {
		this.roles.add(role);
	}

	public UUID getId() {
		return id;
	}

	public String getFullName() {
		return fullName;
	}

	public String getEmail() {
		return email;
	}

	public String getPhone() {
		return phone;
	}

	public String getPasswordHash() {
		return passwordHash;
	}

	public boolean isPhoneVerified() {
		return phoneVerified;
	}

	public String getLocale() {
		return locale;
	}

	public Set<Role> getRoles() {
		return Set.copyOf(roles);
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

}
