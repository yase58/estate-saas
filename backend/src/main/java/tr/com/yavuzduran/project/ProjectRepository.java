package tr.com.yavuzduran.project;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface ProjectRepository extends JpaRepository<Project, UUID> {

	@Query("select p from Project p where lower(p.name) = lower(:name)")
	Optional<Project> findByNameIgnoreCase(String name);

	List<Project> findAllByOrderByName();

	List<Project> findByCategoryOrderByName(ProjectCategory category);

}
