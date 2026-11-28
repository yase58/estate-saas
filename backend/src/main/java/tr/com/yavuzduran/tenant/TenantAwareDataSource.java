package tr.com.yavuzduran.tenant;

import java.sql.Connection;
import java.sql.SQLException;

import javax.sql.DataSource;

import org.springframework.jdbc.datasource.DelegatingDataSource;

/**
 * Sets the PostgreSQL setting {@code app.tenant_id} on every connection handed out by the pool, from
 * {@link TenantContext} (empty when no tenant is bound). RLS policies read it via {@code app_current_tenant()}.
 * Because it is applied on each checkout, a pooled connection never carries a previous request's tenant.
 */
class TenantAwareDataSource extends DelegatingDataSource {

	TenantAwareDataSource(DataSource target) {
		super(target);
	}

	@Override
	public Connection getConnection() throws SQLException {
		return applyTenant(super.getConnection());
	}

	@Override
	public Connection getConnection(String username, String password) throws SQLException {
		return applyTenant(super.getConnection(username, password));
	}

	private static Connection applyTenant(Connection connection) throws SQLException {
		String tenant = TenantContext.current().map(Object::toString).orElse("");
		try (var statement = connection.prepareStatement("select set_config('app.tenant_id', ?, false)")) {
			statement.setString(1, tenant);
			statement.execute();
			return connection;
		}
		catch (SQLException | RuntimeException ex) {
			connection.close();
			throw ex;
		}
	}

}
