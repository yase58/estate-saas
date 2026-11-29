package tr.com.yavuzduran.tenant;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

import tr.com.yavuzduran.support.IntegrationTest;

/** The platform office is stored as such, so it never counts as a customer office. */
@IntegrationTest
class PlatformOfficeTest {

	@Autowired
	TenantService tenants;

	@Autowired
	TransactionTemplate tx;

	@Autowired
	JdbcTemplate jdbc;

	@Test
	void thePlatformOfficeIsFlaggedOnCreation() {
		UUID platform = tenants.platformTenant();
		if (platform == null) {
			UUID id = TenantService.newTenantId();
			TenantContext.run(id, () -> tx.executeWithoutResult(s -> tenants.createPlatform(id)));
			platform = tenants.platformTenant();
			assertThat(platform).isEqualTo(id);
		}
		assertThat(jdbc.queryForList("select id from platform_tenants()", UUID.class)).doesNotContain(platform);
		assertThat(jdbc.queryForList("select app_active_office_ids()", UUID.class)).doesNotContain(platform);
	}
}
