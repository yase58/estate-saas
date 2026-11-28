package tr.com.yavuzduran.customer;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface CustomerRepository extends JpaRepository<Customer, UUID> {

	List<Customer> findAllByOrderByUpdatedAtDesc();

	List<Customer> findAllByOwnerUserIdOrderByUpdatedAtDesc(UUID ownerUserId);

}
