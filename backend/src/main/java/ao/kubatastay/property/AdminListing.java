package ao.kubatastay.property;

import java.util.UUID;

import ao.kubatastay.user.User;

/** A listing with what an admin needs to know about its owner. */
public record AdminListing(PropertyResponse property, Owner owner) {

	public record Owner(UUID id, String name, String email, String phone, boolean verified) {

		static Owner of(User user, boolean verified) {
			return new Owner(user.getId(), user.getFullName(), user.getEmail(), user.getPhone(), verified);
		}

	}

}
