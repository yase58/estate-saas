package tr.com.yavuzduran.project;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface ProjectRepository extends JpaRepository<Project, UUID> {

	@Query("select p from Project p where lower(p.name) = lower(:name)")
	Optional<Project> findByNameIgnoreCase(String name);

	List<Project> findAllByOrderByName();

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select p from Project p where p.id = :id")
	Optional<Project> findLockedById(UUID id);

	List<Project> findByCategoryOrderByName(ProjectCategory category);

}
