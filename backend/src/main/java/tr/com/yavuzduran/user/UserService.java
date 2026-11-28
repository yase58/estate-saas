package tr.com.yavuzduran.user;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import tr.com.yavuzduran.common.ConflictException;
import tr.com.yavuzduran.common.NotFoundException;

/** Users of the current office. Every method runs inside the caller's tenant context. */
@Service
public class UserService {

	private final UserRepository users;

	private final PasswordEncoder passwordEncoder;

	UserService(UserRepository users, PasswordEncoder passwordEncoder) {
		this.users = users;
		this.passwordEncoder = passwordEncoder;
	}

	@Transactional(readOnly = true)
	public List<User> list() {
		return users.findAllByOrderByFullNameAsc();
	}

	@Transactional(readOnly = true)
	public Optional<User> find(UUID id) {
		return users.findById(id);
	}

	@Transactional(readOnly = true)
	public User get(UUID id) {
		return find(id).orElseThrow(() -> new NotFoundException("Kullanıcı bulunamadı"));
	}

	@Transactional
	public User create(String email, String fullName, Role role, String rawPassword) {
		if (role == Role.SUPER_ADMIN) {
			throw new IllegalArgumentException("Bu rol ofis içinden atanamaz");
		}
		try {
			return users.saveAndFlush(new User(email, passwordEncoder.encode(rawPassword), fullName, role));
		}
		catch (DataIntegrityViolationException ex) {
			throw new ConflictException("Bu e-posta adresi zaten kullanılıyor");
		}
	}

	@Transactional
	public User update(UUID id, String fullName, Role role, boolean active) {
		if (role == Role.SUPER_ADMIN) {
			throw new IllegalArgumentException("Bu rol ofis içinden atanamaz");
		}
		User user = get(id);
		user.update(fullName, role, active);
		return user;
	}

	@Transactional
	public void resetPassword(UUID id, String rawPassword) {
		get(id).changePasswordHash(passwordEncoder.encode(rawPassword));
	}

	public String hashPassword(String rawPassword) {
		return passwordEncoder.encode(rawPassword);
	}

	public boolean passwordMatches(String rawPassword, String hash) {
		return passwordEncoder.matches(rawPassword, hash);
	}

}
