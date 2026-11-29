package tr.com.yavuzduran.platform;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.common.NotFoundException;
import tr.com.yavuzduran.platform.dto.OfficeResponse;

/** The caller's own office plan and usage, for its admins (#15). */
@RestController
class OfficeUsageController {

	private final PlatformService platform;

	OfficeUsageController(PlatformService platform) {
		this.platform = platform;
	}

	@GetMapping("/office/usage")
	OfficeResponse usage(@AuthenticationPrincipal CurrentUser user) {
		if (!user.isOfficeAdmin()) {
			throw new NotFoundException("Bulunamadı");
		}
		return platform.ownOffice(user.tenantId());
	}

}
