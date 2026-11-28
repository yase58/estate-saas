package tr.com.yavuzduran.pitch;

import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.common.BadRequestException;
import tr.com.yavuzduran.common.ConflictException;
import tr.com.yavuzduran.common.ForbiddenException;
import tr.com.yavuzduran.common.Ids;
import tr.com.yavuzduran.common.NotFoundException;
import tr.com.yavuzduran.pitch.dto.PitchResponse;
import tr.com.yavuzduran.pitch.dto.PitchTemplateRequest;
import tr.com.yavuzduran.pitch.dto.PitchTemplateResponse;
import tr.com.yavuzduran.project.ProjectService;
import tr.com.yavuzduran.tenant.TenantContext;
import tr.com.yavuzduran.user.User;
import tr.com.yavuzduran.user.UserService;

/** Template-based pitch texts (#8, no AI): every office has at least one template; the office admin edits them. */
@Service
public class PitchService {

	static final String DEFAULT_NAME = "Standart tanıtım";

	static final String DEFAULT_BODY = """
			🏢 {project_name}
			📍 {location}
			🛏 Daire tipleri: {room_types}
			💰 {price_range}
			💳 Ödeme: {payment_plan}
			🔑 Teslim: {delivery}

			{highlights}

			Detaylı bilgi ve randevu için bana yazabilirsiniz.
			{agent_name}""";

	private final PitchTemplateRepository templates;

	private final ProjectService projects;

	private final UserService users;

	PitchService(PitchTemplateRepository templates, ProjectService projects, UserService users) {
		this.templates = templates;
		this.projects = projects;
		this.users = users;
	}

	@Transactional
	public List<PitchTemplateResponse> list() {
		return all().stream().map(PitchTemplateResponse::of).toList();
	}

	@Transactional
	public PitchTemplateResponse create(CurrentUser user, PitchTemplateRequest request) {
		requireAdmin(user);
		String name = request.name().trim();
		checkNameFree(name, null);
		return PitchTemplateResponse.of(templates.save(new PitchTemplate(name, request.body())));
	}

	@Transactional
	public PitchTemplateResponse update(CurrentUser user, UUID id, PitchTemplateRequest request) {
		requireAdmin(user);
		var template = get(id);
		String name = request.name().trim();
		checkNameFree(name, id);
		template.update(name, request.body());
		return PitchTemplateResponse.of(template);
	}

	@Transactional
	public void delete(CurrentUser user, UUID id) {
		requireAdmin(user);
		var template = get(id);
		if (templates.count() <= 1) {
			throw new BadRequestException("Ofisin en az bir şablonu olmalı");
		}
		templates.delete(template);
	}

	/** @param templateId null: the office's first template */
	@Transactional
	public PitchResponse render(CurrentUser user, UUID projectId, UUID templateId) {
		var project = projects.get(projectId);
		var template = templateId == null ? all().getFirst() : get(templateId);
		String agent = users.find(user.userId()).map(User::getFullName).orElse("");
		return new PitchResponse(template.getId(), PitchRenderer.render(template.getBody(), project, agent));
	}

	private List<PitchTemplate> all() {
		var found = templates.findAllByOrderByCreatedAtAscIdAsc();
		if (!found.isEmpty()) {
			return found;
		}
		templates.insertIfAbsent(Ids.newId(), TenantContext.require(), DEFAULT_NAME, DEFAULT_BODY);
		return templates.findAllByOrderByCreatedAtAscIdAsc();
	}

	private PitchTemplate get(UUID id) {
		return templates.findById(id).orElseThrow(() -> new NotFoundException("Şablon bulunamadı"));
	}

	private void checkNameFree(String name, UUID self) {
		templates.findByNameIgnoreCase(name).filter(t -> !t.getId().equals(self)).ifPresent(t -> {
			throw new ConflictException("Bu adla bir şablon zaten var");
		});
	}

	private static void requireAdmin(CurrentUser user) {
		if (!user.isOfficeAdmin()) {
			throw new ForbiddenException("Şablonları yalnızca ofis yöneticisi düzenleyebilir");
		}
	}

}
