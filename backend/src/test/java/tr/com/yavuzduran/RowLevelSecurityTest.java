package tr.com.yavuzduran;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;

import tr.com.yavuzduran.support.Fixtures;
import tr.com.yavuzduran.support.IntegrationTest;
import tr.com.yavuzduran.tenant.TenantContext;
import tr.com.yavuzduran.user.Role;

/** The database itself enforces tenant isolation for the application role, independent of Hibernate. */
@IntegrationTest
class RowLevelSecurityTest {

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	Fixtures fixtures;

	@Test
	void applicationRoleCannotBypassRls() {
		var role = jdbc.queryForMap("select current_user as name, rolsuper, rolbypassrls from pg_roles "
				+ "where rolname = current_user");
		assertThat(role.get("name")).isEqualTo("estate_app");
		assertThat(role.get("rolsuper")).isEqualTo(false);
		assertThat(role.get("rolbypassrls")).isEqualTo(false);
	}

	@Test
	void rowsOfAnotherTenantAreInvisibleAndCannotBeWritten() {
		UUID officeA = fixtures.office("A");
		UUID officeB = fixtures.office("B");
		var agentA = fixtures.user(officeA, Role.AGENT);
		UUID customerId = UUID.randomUUID();
		TenantContext.run(officeA, () -> jdbc.update(
				"insert into customers (id, tenant_id, owner_user_id, full_name) values (?, ?, ?, 'Ayşe')", customerId,
				officeA, agentA.id()));

		String count = "select count(*) from customers where id = ?";
		assertThat(TenantContext.call(officeA, () -> jdbc.queryForObject(count, Long.class, customerId))).isOne();
		assertThat(TenantContext.call(officeB, () -> jdbc.queryForObject(count, Long.class, customerId))).isZero();
		assertThat(jdbc.queryForObject(count, Long.class, customerId)).as("no tenant bound").isZero();

		assertThat(TenantContext.call(officeB,
				() -> jdbc.update("update customers set full_name = 'x' where id = ?", customerId)))
			.isZero();
		assertThat(TenantContext.call(officeB, () -> jdbc.update("delete from customers where id = ?", customerId)))
			.isZero();
		assertThatThrownBy(() -> TenantContext.run(officeB, () -> jdbc.update(
				"insert into customers (id, tenant_id, owner_user_id, full_name) values (?, ?, ?, 'Sahte')",
				UUID.randomUUID(), officeA, agentA.id())))
			.isInstanceOf(DataAccessException.class)
			.rootCause()
			.hasMessageContaining("row-level security");
		assertThat(TenantContext.call(officeB, () -> jdbc.queryForObject("select count(*) from users", Long.class)))
			.isZero();
		assertThat(TenantContext.call(officeB, () -> jdbc.queryForObject("select count(*) from tenants", Long.class)))
			.isOne();
	}

}
