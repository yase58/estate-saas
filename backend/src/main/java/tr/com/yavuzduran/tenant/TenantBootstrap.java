package tr.com.yavuzduran.tenant;

import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import tr.com.yavuzduran.common.AppProperties;
import tr.com.yavuzduran.user.Role;
import tr.com.yavuzduran.user.UserService;

/**
 * Creates the first office and its admin from {@code app.bootstrap.*} when the database has no office yet
 * (Phase 1 has no public sign-up, ADR-0006). Does nothing once any office exists.
 */
@Component
class TenantBootstrap implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(TenantBootstrap.class);

	private final TenantService tenants;

	private final UserService users;

	private final TransactionTemplate tx;

	private final AppProperties.Bootstrap settings;

	TenantBootstrap(TenantService tenants, UserService users, TransactionTemplate tx, AppProperties properties) {
		this.tenants = tenants;
		this.users = users;
		this.tx = tx;
		this.settings = properties.bootstrap();
	}

	@Override
	public void run(ApplicationArguments args) {
		createFirstOffice();
		createPlatformAdmin();
	}

	private void createPlatformAdmin() {
		if (isBlank(settings.platformAdminEmail()) || isBlank(settings.platformAdminPassword())
				|| tenants.platformAdminExists()) {
			return;
		}
		if (settings.platformAdminPassword().length() < 8) {
			log.error("APP_BOOTSTRAP_PLATFORM_ADMIN_PASSWORD must have at least 8 characters; operator not created");
			return;
		}
		UUID existing = tenants.platformTenant();
		UUID platform = existing != null ? existing : TenantService.newTenantId();
		try {
			TenantContext.run(platform, () -> tx.executeWithoutResult(s -> {
				if (existing == null) {
					tenants.createPlatform(platform);
				}
				users.createPlatformAdmin(settings.platformAdminEmail(), settings.platformAdminName(),
						settings.platformAdminPassword());
			}));
			log.info("Created platform operator {}", settings.platformAdminEmail());
		}
		catch (RuntimeException ex) {
			// e.g. the email already belongs to an office user: the app still starts, the operator is missing
			log.error("Could not create the platform operator {}", settings.platformAdminEmail(), ex);
		}
	}

	private void createFirstOffice() {
		if (tenants.anyTenantExists()) {
			return;
		}
		if (isBlank(settings.officeName()) || isBlank(settings.adminEmail()) || isBlank(settings.adminPassword())) {
			log.warn("No office exists and app.bootstrap.* is not configured; nobody can log in yet");
			return;
		}
		var tenantId = TenantService.newTenantId();
		TenantContext.run(tenantId, () -> tx.executeWithoutResult(s -> {
			tenants.create(tenantId, settings.officeName());
			users.create(settings.adminEmail(), settings.adminName(), Role.TENANT_ADMIN, settings.adminPassword());
		}));
		log.info("Created first office '{}' with admin {}", settings.officeName(), settings.adminEmail());
	}

	private static boolean isBlank(String value) {
		return value == null || value.isBlank();
	}

}
