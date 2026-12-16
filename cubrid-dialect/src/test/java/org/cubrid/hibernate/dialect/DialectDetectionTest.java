package org.cubrid.hibernate.dialect;

import java.util.Map;

import org.hibernate.boot.registry.StandardServiceRegistry;
import org.hibernate.boot.registry.StandardServiceRegistryBuilder;
import org.hibernate.dialect.Dialect;
import org.hibernate.engine.jdbc.spi.JdbcServices;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * Which dialect Hibernate ORM picks with this jar on the class path. Needs no database.
 */
class DialectDetectionTest {

	@Test
	void cubridNeedsNoSetting() {
		final Dialect dialect = resolveDialect( Map.of(
				"jakarta.persistence.database-product-name", "CUBRID",
				"jakarta.persistence.database-major-version", "11",
				"jakarta.persistence.database-minor-version", "4"
		) );
		assertInstanceOf( CUBRIDDialect.class, dialect );
		assertEquals( 11, dialect.getVersion().getMajor() );
		assertEquals( 4, dialect.getVersion().getMinor() );
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"CUBRID",
			"org.cubrid.hibernate.dialect.CUBRIDDialect",
			//the name used up to Hibernate ORM 5.6, so with eGovFrame 4
			"org.hibernate.dialect.CUBRIDDialect"
	})
	void dialectSettingSelectsIt(String name) {
		assertInstanceOf( CUBRIDDialect.class, resolveDialect( Map.of( "hibernate.dialect", name ) ) );
	}

	@Test
	void otherDatabasesKeepTheirDialect() {
		final Dialect dialect = resolveDialect( Map.of(
				"jakarta.persistence.database-product-name", "MySQL",
				"jakarta.persistence.database-major-version", "8",
				"jakarta.persistence.database-minor-version", "0"
		) );
		assertFalse( dialect instanceof CUBRIDDialect );
	}

	private static Dialect resolveDialect(Map<String, Object> settings) {
		final StandardServiceRegistry registry = new StandardServiceRegistryBuilder()
				.applySettings( settings )
				.applySetting( "hibernate.boot.allow_jdbc_metadata_access", "false" )
				.build();
		try {
			return registry.requireService( JdbcServices.class ).getDialect();
		}
		finally {
			StandardServiceRegistryBuilder.destroy( registry );
		}
	}
}
