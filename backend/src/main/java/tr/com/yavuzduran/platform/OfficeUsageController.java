package tr.com.yavuzduran.platform;

import jakarta.validation.Valid;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import tr.com.yavuzduran.auth.CurrentUser;
import tr.com.yavuzduran.common.NotFoundException;
import tr.com.yavuzduran.platform.dto.OfficeResponse;
import tr.com.yavuzduran.platform.dto.OfficeSettings;
import tr.com.yavuzduran.tenant.TenantService;

/** The caller's own office: plan usage (#15) and settings (#18). Usage and changes are for its admins. */
@RestController
class OfficeUsageController {

	private final PlatformService platform;

	private final TenantService tenants;

	OfficeUsageController(PlatformService platform, TenantService tenants) {
		this.platform = platform;
		this.tenants = tenants;
	}

	@GetMapping("/office/settings")
	OfficeSettings settings(@AuthenticationPrincipal CurrentUser user) {
		return new OfficeSettings(tenants.current().getCoolingAlertDays());
	}

	@PutMapping("/office/settings")
	OfficeSettings changeSettings(@AuthenticationPrincipal CurrentUser user,
			@Valid @RequestBody OfficeSettings settings) {
		if (!user.isOfficeAdmin()) {
			throw new NotFoundException("Bulunamadı");
		}
		tenants.changeCoolingAlertDays(settings.coolingAlertDays());
		return new OfficeSettings(tenants.current().getCoolingAlertDays());
	}

	@GetMapping("/office/usage")
	OfficeResponse usage(@AuthenticationPrincipal CurrentUser user) {
		if (!user.isOfficeAdmin()) {
			throw new NotFoundException("Bulunamadı");
		}
		return platform.ownOffice(user.tenantId());
	}

}
