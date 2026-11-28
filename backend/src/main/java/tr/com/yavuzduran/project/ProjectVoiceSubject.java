package tr.com.yavuzduran.project;

import java.util.UUID;

import org.springframework.stereotype.Component;

import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.common.NotFoundException;
import tr.com.yavuzduran.voice.SubjectType;
import tr.com.yavuzduran.voice.VoiceSubject;

/** Spoken project descriptions (#8): every member of the office may describe a project. */
@Component
class ProjectVoiceSubject implements VoiceSubject {

	private final ProjectRepository projects;

	ProjectVoiceSubject(ProjectRepository projects) {
		this.projects = projects;
	}

	@Override
	public SubjectType type() {
		return SubjectType.PROJECT;
	}

	@Override
	public void checkAccess(CurrentUser user, UUID id) {
		if (!projects.existsById(id)) {
			throw new NotFoundException("Proje bulunamadı");
		}
	}

	@Override
	public void lockForWrite(CurrentUser user, UUID id) {
		projects.findLockedById(id).orElseThrow(() -> new NotFoundException("Proje bulunamadı"));
	}

	@Override
	public void appendToDescription(UUID id, String block) {
		projects.findById(id).ifPresent(p -> p.appendBlock(block));
	}

}
