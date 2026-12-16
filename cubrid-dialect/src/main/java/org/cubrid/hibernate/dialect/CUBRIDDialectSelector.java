package org.cubrid.hibernate.dialect;

import org.hibernate.boot.registry.selector.spi.DialectSelector;
import org.hibernate.dialect.Dialect;

/**
 * Keeps an application running whose {@code hibernate.dialect} still names the class that
 * Hibernate 5 had in hibernate-core, and accepts the short name {@code CUBRID}.
 */
public class CUBRIDDialectSelector implements DialectSelector {

	@Override
	public Class<? extends Dialect> resolve(String name) {
		return switch ( name ) {
			case "CUBRID", "org.hibernate.dialect.CUBRIDDialect" -> CUBRIDDialect.class;
			default -> null;
		};
	}
}
