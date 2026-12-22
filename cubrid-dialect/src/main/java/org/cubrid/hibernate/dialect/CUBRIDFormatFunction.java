package org.cubrid.hibernate.dialect;

import java.util.List;

import org.hibernate.dialect.function.FormatFunction;
import org.hibernate.metamodel.mapping.JdbcMappingContainer;
import org.hibernate.query.ReturnableType;
import org.hibernate.sql.ast.SqlAstTranslator;
import org.hibernate.sql.ast.spi.SqlAppender;
import org.hibernate.sql.ast.tree.SqlAstNode;
import org.hibernate.sql.ast.tree.expression.Expression;
import org.hibernate.type.spi.TypeConfiguration;

import jakarta.persistence.TemporalType;

import static org.hibernate.type.spi.TypeConfiguration.getSqlTemporalType;

/**
 * CUBRID-specific {@code format()}: renders {@code date_format()}, which neither pads day and month
 * names nor rejects the time fields of a {@code DATE} the way {@code to_char()} does. A {@code TIME}
 * operand, which {@code date_format()} rejects, is rendered with {@code time_format()} instead.
 */
class CUBRIDFormatFunction extends FormatFunction {

	CUBRIDFormatFunction(TypeConfiguration typeConfiguration) {
		super( "date_format", typeConfiguration );
	}

	@Override
	public void render(
			SqlAppender sqlAppender,
			List<? extends SqlAstNode> sqlAstArguments,
			ReturnableType<?> returnType,
			SqlAstTranslator<?> walker) {
		final SqlAstNode expression = sqlAstArguments.get( 0 );
		sqlAppender.appendSql( isTime( expression ) ? "time_format(" : "date_format(" );
		expression.accept( walker );
		sqlAppender.append( ',' );
		sqlAstArguments.get( 1 ).accept( walker );
		sqlAppender.append( ')' );
	}

	private static boolean isTime(SqlAstNode expression) {
		if ( expression instanceof Expression ) {
			final JdbcMappingContainer type = ( (Expression) expression ).getExpressionType();
			return type != null && type.getJdbcTypeCount() == 1 && getSqlTemporalType( type ) == TemporalType.TIME;
		}
		return false;
	}
}
