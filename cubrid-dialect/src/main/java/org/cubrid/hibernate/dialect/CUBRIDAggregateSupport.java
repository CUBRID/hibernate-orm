package org.cubrid.hibernate.dialect;

import java.util.LinkedHashMap;
import java.util.Map;

import org.hibernate.dialect.aggregate.AggregateSupport;
import org.hibernate.dialect.aggregate.AggregateSupportImpl;
import org.hibernate.mapping.AggregateColumn;
import org.hibernate.mapping.Column;
import org.hibernate.metamodel.mapping.JdbcMapping;
import org.hibernate.metamodel.mapping.SelectableMapping;
import org.hibernate.metamodel.mapping.SelectablePath;
import org.hibernate.sql.ast.SqlAstNodeRenderingMode;
import org.hibernate.sql.ast.SqlAstTranslator;
import org.hibernate.sql.ast.spi.SqlAppender;
import org.hibernate.type.spi.TypeConfiguration;

import static org.hibernate.type.SqlTypes.BINARY;
import static org.hibernate.type.SqlTypes.BOOLEAN;
import static org.hibernate.type.SqlTypes.CHAR;
import static org.hibernate.type.SqlTypes.CLOB;
import static org.hibernate.type.SqlTypes.DATE;
import static org.hibernate.type.SqlTypes.DECIMAL;
import static org.hibernate.type.SqlTypes.DOUBLE;
import static org.hibernate.type.SqlTypes.DURATION;
import static org.hibernate.type.SqlTypes.ENUM;
import static org.hibernate.type.SqlTypes.FLOAT;
import static org.hibernate.type.SqlTypes.JSON;
import static org.hibernate.type.SqlTypes.JSON_ARRAY;
import static org.hibernate.type.SqlTypes.LONG32NVARCHAR;
import static org.hibernate.type.SqlTypes.LONG32VARBINARY;
import static org.hibernate.type.SqlTypes.LONG32VARCHAR;
import static org.hibernate.type.SqlTypes.NCHAR;
import static org.hibernate.type.SqlTypes.NCLOB;
import static org.hibernate.type.SqlTypes.NUMERIC;
import static org.hibernate.type.SqlTypes.NVARCHAR;
import static org.hibernate.type.SqlTypes.REAL;
import static org.hibernate.type.SqlTypes.TIME;
import static org.hibernate.type.SqlTypes.TIMESTAMP;
import static org.hibernate.type.SqlTypes.TIMESTAMP_UTC;
import static org.hibernate.type.SqlTypes.VARBINARY;
import static org.hibernate.type.SqlTypes.VARCHAR;

/**
 * CUBRID aggregate support for embeddables stored as {@code json}.
 */
class CUBRIDAggregateSupport extends AggregateSupportImpl {

	static final AggregateSupport INSTANCE = new CUBRIDAggregateSupport();

	@Override
	public String aggregateComponentCustomReadExpression(
			String template,
			String placeholder,
			String aggregateParentReadExpression,
			String columnExpression,
			AggregateColumn aggregateColumn,
			Column column) {
		checkJson( aggregateColumn.getTypeCode() );
		final String member = queryExpression( aggregateParentReadExpression, columnExpression );
		final String expression = switch ( column.getTypeCode() ) {
			case JSON, JSON_ARRAY -> member;
			case BOOLEAN -> "case " + member
					+ " when cast('true' as json) then true when cast('false' as json) then false end";
			// binary data is written as hex
			case BINARY, VARBINARY, LONG32VARBINARY -> "cast(json_unquote(" + member + ") as bit varying)";
			// casting text with a 'T' separator to datetime silently drops the time
			case TIMESTAMP, TIMESTAMP_UTC ->
					"cast(replace(json_unquote(" + member + "),'T',' ') as " + column.getTypeName() + ')';
			default -> "cast(json_unquote(" + member + ") as " + columnCastType( column ) + ')';
		};
		return template.replace( placeholder, expression );
	}

	private static String columnCastType(Column column) {
		return switch ( column.getTypeCode() ) {
			// a cast to char keeps only the first character
			case CHAR, NCHAR, VARCHAR, NVARCHAR, LONG32VARCHAR, LONG32NVARCHAR, CLOB, NCLOB, ENUM -> "varchar";
			// a cast rejects an explicit binary precision, e.g. float(53)
			case FLOAT, REAL, DOUBLE -> "double";
			default -> column.getTypeName();
		};
	}

	private static String queryExpression(String aggregateParentReadExpression, String columnExpression) {
		return "nullif(json_extract(" + aggregateParentReadExpression + ",'$." + columnExpression + "'),cast('null' as json))";
	}

	private static void checkJson(int aggregateSqlTypeCode) {
		if ( aggregateSqlTypeCode != JSON && aggregateSqlTypeCode != JSON_ARRAY ) {
			throw new IllegalArgumentException( "Unsupported aggregate SQL type: " + aggregateSqlTypeCode );
		}
	}

	/**
	 * Renders a value so that CUBRID's JSON functions accept it.
	 */
	private static String jsonCustomWriteExpression(String writeExpression, JdbcMapping jdbcMapping) {
		// CUBRID's JSON functions reject temporal, LOB and binary values, and true is just 1
		return switch ( jdbcMapping.getJdbcType().getDefaultSqlTypeCode() ) {
			case BINARY, VARBINARY, LONG32VARBINARY -> "hex(" + writeExpression + ")";
			case BOOLEAN -> "case (" + writeExpression
					+ ") when true then cast('true' as json) when false then cast('false' as json) end";
			case DATE -> "date_format(" + writeExpression + ",'%Y-%m-%d')";
			case TIME -> "time_format(" + writeExpression + ",'%H:%i:%s')";
			case TIMESTAMP -> "date_format(" + writeExpression + ",'%Y-%m-%dT%T.%f')";
			case TIMESTAMP_UTC -> "date_format(" + writeExpression + ",'%Y-%m-%dT%T.%fZ')";
			case CLOB, NCLOB -> "clob_to_char(" + writeExpression + ")";
			// a numeric becomes a double in JSON, so parse its text to keep integers exact
			case NUMERIC, DECIMAL, DURATION -> "cast(cast(" + writeExpression + " as varchar) as json)";
			default -> writeExpression;
		};
	}

	@Override
	public String aggregateComponentAssignmentExpression(
			String aggregateParentAssignmentExpression,
			String columnExpression,
			AggregateColumn aggregateColumn,
			Column column) {
		checkJson( aggregateColumn.getTypeCode() );
		// For JSON we always have to replace the whole object
		return aggregateParentAssignmentExpression;
	}

	@Override
	public boolean requiresAggregateCustomWriteExpressionRenderer(int aggregateSqlTypeCode) {
		return aggregateSqlTypeCode == JSON;
	}

	@Override
	public WriteExpressionRenderer aggregateCustomWriteExpressionRenderer(
			SelectableMapping aggregateColumn,
			SelectableMapping[] columnsToUpdate,
			TypeConfiguration typeConfiguration) {
		final int aggregateSqlTypeCode = aggregateColumn.getJdbcMapping().getJdbcType().getDefaultSqlTypeCode();
		if ( aggregateSqlTypeCode == JSON ) {
			return new RootJsonWriteExpression( aggregateColumn, columnsToUpdate );
		}
		throw new IllegalArgumentException( "Unsupported aggregate SQL type: " + aggregateSqlTypeCode );
	}

	private interface JsonWriteExpression {
		void append(
				SqlAppender sb,
				String path,
				SqlAstTranslator<?> translator,
				AggregateColumnWriteExpression expression);
	}

	private static class AggregateJsonWriteExpression implements JsonWriteExpression {
		private final Map<String, JsonWriteExpression> subExpressions = new LinkedHashMap<>();

		protected void initializeSubExpressions(SelectableMapping[] columns) {
			for ( SelectableMapping column : columns ) {
				final SelectablePath[] parts = column.getSelectablePath().getParts();
				AggregateJsonWriteExpression currentAggregate = this;
				for ( int i = 1; i < parts.length - 1; i++ ) {
					currentAggregate = (AggregateJsonWriteExpression) currentAggregate.subExpressions.computeIfAbsent(
							parts[i].getSelectableName(),
							k -> new AggregateJsonWriteExpression()
					);
				}
				currentAggregate.subExpressions.put(
						parts[parts.length - 1].getSelectableName(),
						new BasicJsonWriteExpression(
								column,
								jsonCustomWriteExpression( column.getWriteExpression(), column.getJdbcMapping() )
						)
				);
			}
		}

		@Override
		public void append(
				SqlAppender sb,
				String path,
				SqlAstTranslator<?> translator,
				AggregateColumnWriteExpression expression) {
			for ( Map.Entry<String, JsonWriteExpression> entry : subExpressions.entrySet() ) {
				final String column = entry.getKey();
				final JsonWriteExpression value = entry.getValue();
				final String subPath = queryExpression( path, column );
				sb.append( ',' );
				if ( value instanceof AggregateJsonWriteExpression ) {
					sb.append( "'$." );
					sb.append( column );
					sb.append( "',json_set(coalesce(" );
					sb.append( subPath );
					sb.append( ",json_object())" );
					value.append( sb, subPath, translator, expression );
					sb.append( ')' );
				}
				else {
					value.append( sb, subPath, translator, expression );
				}
			}
		}
	}

	private static class RootJsonWriteExpression extends AggregateJsonWriteExpression
			implements WriteExpressionRenderer {
		private final boolean nullable;
		private final String path;

		RootJsonWriteExpression(SelectableMapping aggregateColumn, SelectableMapping[] columns) {
			this.nullable = aggregateColumn.isNullable();
			this.path = aggregateColumn.getSelectionExpression();
			initializeSubExpressions( columns );
		}

		@Override
		public void render(
				SqlAppender sqlAppender,
				SqlAstTranslator<?> translator,
				AggregateColumnWriteExpression aggregateColumnWriteExpression,
				String qualifier) {
			final String basePath = qualifier == null || qualifier.isBlank() ? path : qualifier + "." + path;
			sqlAppender.append( "json_set(" );
			if ( nullable ) {
				sqlAppender.append( "coalesce(" );
				sqlAppender.append( basePath );
				sqlAppender.append( ",json_object())" );
			}
			else {
				sqlAppender.append( basePath );
			}
			append( sqlAppender, basePath, translator, aggregateColumnWriteExpression );
			sqlAppender.append( ')' );
		}
	}

	private static class BasicJsonWriteExpression implements JsonWriteExpression {

		private final SelectableMapping selectableMapping;
		private final String customWriteExpressionStart;
		private final String customWriteExpressionEnd;

		BasicJsonWriteExpression(SelectableMapping selectableMapping, String customWriteExpression) {
			final int parameter = customWriteExpression.indexOf( '?' );
			this.selectableMapping = selectableMapping;
			this.customWriteExpressionStart = customWriteExpression.substring( 0, parameter );
			this.customWriteExpressionEnd = customWriteExpression.substring( parameter + 1 );
		}

		@Override
		public void append(
				SqlAppender sb,
				String path,
				SqlAstTranslator<?> translator,
				AggregateColumnWriteExpression expression) {
			sb.append( "'$." );
			sb.append( selectableMapping.getSelectableName() );
			sb.append( "'," );
			sb.append( customWriteExpressionStart );
			// We use NO_UNTYPED here so that expressions which require type inference are casted explicitly,
			// since we don't know how the custom write expression looks like where this is embedded,
			// so we have to be pessimistic and avoid ambiguities
			translator.render( expression.getValueExpression( selectableMapping ), SqlAstNodeRenderingMode.NO_UNTYPED );
			sb.append( customWriteExpressionEnd );
		}
	}
}
