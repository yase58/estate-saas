package tr.com.yavuzduran.project;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

interface ProjectImageRepository extends JpaRepository<ProjectImage, UUID> {

	List<ProjectImage> findByProjectIdOrderByPositionAscCreatedAtAsc(UUID projectId);

	List<ProjectImage> findByProjectIdInOrderByPositionAscCreatedAtAsc(Collection<UUID> projectIds);

	long countByProjectId(UUID projectId);

}
