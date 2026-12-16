package org.cubrid.hibernate.dialect;

import java.sql.CallableStatement;
import java.sql.PreparedStatement;
import java.sql.SQLException;

import org.hibernate.type.descriptor.WrapperOptions;
import org.hibernate.type.descriptor.java.JavaType;
import org.hibernate.type.descriptor.jdbc.BasicBinder;
import org.hibernate.type.descriptor.jdbc.ClobJdbcType;

/**
 * Binds a CLOB as a {@code String}, since the CUBRID JDBC driver has no stream-based LOB binding,
 * but reads it back with {@code getClob()}. The driver's {@code getString()} returns the value
 * without updating its {@code wasNull} flag when the column is a LOB, so a LOB read after a null
 * column would be discarded as null.
 */
class CUBRIDClobJdbcType extends ClobJdbcType {

	static final CUBRIDClobJdbcType INSTANCE = new CUBRIDClobJdbcType();

	@Override
	public String toString() {
		return "ClobTypeDescriptor(CUBRID)";
	}

	@Override
	protected <X> BasicBinder<X> getClobBinder(JavaType<X> javaType) {
		return new BasicBinder<>( javaType, this ) {
			@Override
			protected void doBind(PreparedStatement st, X value, int index, WrapperOptions options)
					throws SQLException {
				st.setString( index, javaType.unwrap( value, String.class, options ) );
			}

			@Override
			protected void doBind(CallableStatement st, X value, String name, WrapperOptions options)
					throws SQLException {
				st.setString( name, javaType.unwrap( value, String.class, options ) );
			}
		};
	}
}
