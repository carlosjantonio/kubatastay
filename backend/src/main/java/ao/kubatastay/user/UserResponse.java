package ao.kubatastay.user;

import java.util.Set;
import java.util.UUID;

public record UserResponse(UUID id, String fullName, String email, String phone, boolean phoneVerified,
		String locale, Set<Role> roles) {

	public static UserResponse from(User user) {
		return new UserResponse(user.getId(), user.getFullName(), user.getEmail(), user.getPhone(),
				user.isPhoneVerified(), user.getLocale(), user.getRoles());
	}

}
