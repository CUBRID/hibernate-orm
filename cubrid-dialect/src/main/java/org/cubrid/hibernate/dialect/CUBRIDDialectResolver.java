package org.cubrid.hibernate.dialect;

import org.hibernate.dialect.Dialect;
import org.hibernate.engine.jdbc.dialect.spi.DialectResolutionInfo;
import org.hibernate.engine.jdbc.dialect.spi.DialectResolver;

/**
 * Selects {@link CUBRIDDialect} for a CUBRID connection, so that an application only has to add
 * this jar and needs no {@code hibernate.dialect} setting.
 */
public class CUBRIDDialectResolver implements DialectResolver {

	@Override
	public Dialect resolveDialect(DialectResolutionInfo info) {
		return "CUBRID".equalsIgnoreCase( info.getDatabaseName() ) ? new CUBRIDDialect( info ) : null;
	}
}
