package tr.com.yavuzduran.user;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface UserRepository extends JpaRepository<User, UUID> {

	List<User> findAllByRoleNotOrderByFullNameAsc(Role role);

	long countByRoleAndActiveTrue(Role role);

	long countByActiveTrueAndRoleNot(Role role);

}
