package com.barnakdimon.ticketbooking.users;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;

import com.barnakdimon.ticketbooking.common.ConflictException;
import com.barnakdimon.ticketbooking.common.InvalidRequestException;
import com.barnakdimon.ticketbooking.common.NotFoundException;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Methods that hash are not transactional: hashing is slow and must not hold a database connection. */
@Service
public class UserService {

	/** BCrypt ignores everything after this length. */
	private static final int MAX_PASSWORD_BYTES = 72;

	private final UserRepository users;

	private final PasswordEncoder passwordEncoder;

	private final String hashForUnknownUsers;

	UserService(UserRepository users, PasswordEncoder passwordEncoder) {
		this.users = users;
		this.passwordEncoder = passwordEncoder;
		this.hashForUnknownUsers = passwordEncoder.encode("not a real password");
	}

	/** The same person may type their email in different ways. */
	public static String normalizeEmail(String email) {
		return email.strip().toLowerCase(Locale.ROOT);
	}

	public UserAccount create(String email, String password, Role role) {
		if (password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
			throw new InvalidRequestException("The password is too long");
		}
		try {
			User user = users.save(new User(normalizeEmail(email), passwordEncoder.encode(password), role));
			return new UserAccount(user.getId(), user.getRole());
		}
		catch (DataIntegrityViolationException ex) {
			throw new ConflictException("This email is already registered");
		}
	}

	/** Returns the user only if the password is correct. */
	public Optional<UserAccount> authenticate(String email, String password) {
		Optional<User> user = users.findByLowerCaseEmail(normalizeEmail(email));
		// Always check a hash, so the response time does not reveal whether the email is registered.
		String hash = user.map(User::getPasswordHash).orElse(hashForUnknownUsers);
		boolean correct = passwordEncoder.matches(password, hash);
		return user.filter(found -> correct).map(found -> new UserAccount(found.getId(), found.getRole()));
	}

	public Optional<UserAccount> findByEmail(String email) {
		return users.findByLowerCaseEmail(normalizeEmail(email))
			.map(user -> new UserAccount(user.getId(), user.getRole()));
	}

	/** Until the caller's transaction ends, other transactions that lock the same user wait. */
	@Transactional(propagation = Propagation.MANDATORY)
	public void lock(long userId) {
		if (users.lockById(userId).isEmpty()) {
			throw new NotFoundException("User " + userId + " not found");
		}
	}

}
