package org.cubrid.hibernate.dialect;

import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.sql.Types;
import java.time.ZonedDateTime;
import java.time.temporal.TemporalAccessor;
import java.util.Calendar;
import java.util.Date;
import java.util.TimeZone;
import java.util.UUID;

import org.hibernate.QueryTimeoutException;
import org.hibernate.boot.model.FunctionContributions;
import org.hibernate.boot.model.TypeContributions;
import org.hibernate.dialect.DatabaseVersion;
import org.hibernate.dialect.Dialect;
import org.hibernate.dialect.DmlTargetColumnQualifierSupport;
import org.hibernate.dialect.FunctionalDependencyAnalysisSupport;
import org.hibernate.dialect.FunctionalDependencyAnalysisSupportImpl;
import org.hibernate.dialect.MySQLCastingJsonJdbcType;
import org.hibernate.dialect.MySQLDialect;
import org.hibernate.dialect.NationalizationSupport;
import org.hibernate.dialect.NullOrdering;
import org.hibernate.dialect.TimeZoneSupport;
import org.hibernate.dialect.VarcharUUIDJdbcType;
import org.hibernate.dialect.aggregate.AggregateSupport;
import org.hibernate.dialect.function.CommonFunctionFactory;
import org.hibernate.dialect.function.TruncFunction;
import org.hibernate.dialect.identity.IdentityColumnSupport;
import org.hibernate.dialect.pagination.LimitHandler;
import org.hibernate.dialect.pagination.LimitLimitHandler;
import org.hibernate.dialect.sequence.SequenceSupport;
import org.hibernate.engine.jdbc.Size;
import org.hibernate.engine.jdbc.dialect.spi.DialectResolutionInfo;
import org.hibernate.engine.jdbc.env.spi.IdentifierCaseStrategy;
import org.hibernate.engine.jdbc.env.spi.IdentifierHelper;
import org.hibernate.engine.jdbc.env.spi.IdentifierHelperBuilder;
import org.hibernate.engine.jdbc.env.spi.NameQualifierSupport;
import org.hibernate.engine.jdbc.env.spi.SchemaNameResolver;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.hibernate.exception.ConstraintViolationException;
import org.hibernate.exception.LockAcquisitionException;
import org.hibernate.exception.SQLGrammarException;
import org.hibernate.exception.spi.SQLExceptionConversionDelegate;
import org.hibernate.exception.spi.TemplatedViolatedConstraintNameExtractor;
import org.hibernate.exception.spi.ViolatedConstraintNameExtractor;
import org.hibernate.query.SemanticException;
import org.hibernate.query.sqm.CastType;
import org.hibernate.query.sqm.IntervalType;
import org.hibernate.query.sqm.TemporalUnit;
import org.hibernate.query.sqm.function.SqmFunctionRegistry;
import org.hibernate.service.ServiceRegistry;
import org.hibernate.sql.ast.SqlAstTranslator;
import org.hibernate.sql.ast.SqlAstTranslatorFactory;
import org.hibernate.sql.ast.spi.SqlAppender;
import org.hibernate.sql.ast.spi.StandardSqlAstTranslatorFactory;
import org.hibernate.sql.ast.tree.Statement;
import org.hibernate.sql.exec.spi.JdbcOperation;
import org.hibernate.tool.schema.extract.spi.SequenceInformationExtractor;
import org.hibernate.type.BasicTypeRegistry;
import org.hibernate.type.JavaObjectType;
import org.hibernate.type.NullType;
import org.hibernate.type.StandardBasicTypes;
import org.hibernate.type.descriptor.java.JavaType;
import org.hibernate.type.descriptor.jdbc.ArrayJdbcType;
import org.hibernate.type.descriptor.jdbc.BlobJdbcType;
import org.hibernate.type.descriptor.jdbc.JdbcType;
import org.hibernate.type.descriptor.jdbc.NullJdbcType;
import org.hibernate.type.descriptor.jdbc.ObjectNullAsNullTypeJdbcType;
import org.hibernate.type.descriptor.jdbc.spi.JdbcTypeRegistry;
import org.hibernate.type.descriptor.sql.internal.BinaryFloatDdlType;
import org.hibernate.type.descriptor.sql.internal.CapacityDependentDdlType;
import org.hibernate.type.descriptor.sql.internal.DdlTypeImpl;
import org.hibernate.type.descriptor.sql.spi.DdlTypeRegistry;
import org.hibernate.type.spi.TypeConfiguration;

import jakarta.persistence.TemporalType;

import static org.hibernate.exception.spi.TemplatedViolatedConstraintNameExtractor.extractUsingTemplate;
import static org.hibernate.internal.util.JdbcExceptionHelper.extractErrorCode;
import static org.hibernate.type.SqlTypes.BINARY;
import static org.hibernate.type.SqlTypes.BLOB;
import static org.hibernate.type.SqlTypes.BOOLEAN;
import static org.hibernate.type.SqlTypes.DOUBLE;
import static org.hibernate.type.SqlTypes.FLOAT;
import static org.hibernate.type.SqlTypes.JSON;
import static org.hibernate.type.SqlTypes.LONGVARBINARY;
import static org.hibernate.type.SqlTypes.NCLOB;
import static org.hibernate.type.SqlTypes.REAL;
import static org.hibernate.type.SqlTypes.TIME;
import static org.hibernate.type.SqlTypes.TIMESTAMP;
import static org.hibernate.type.SqlTypes.TIMESTAMP_WITH_TIMEZONE;
import static org.hibernate.type.SqlTypes.TIME_WITH_TIMEZONE;
import static org.hibernate.type.SqlTypes.TINYINT;
import static org.hibernate.type.SqlTypes.UUID;
import static org.hibernate.type.SqlTypes.VARBINARY;
import static org.hibernate.type.descriptor.DateTimeUtils.appendAsDate;
import static org.hibernate.type.descriptor.DateTimeUtils.appendAsLocalTime;
import static org.hibernate.type.descriptor.DateTimeUtils.appendAsTimestampWithMicros;
import static org.hibernate.type.descriptor.DateTimeUtils.appendAsTimestampWithMillis;

/**
 * A Hibernate ORM 6.6 dialect for CUBRID 10.2 and above.
 * <p>
 * This is the {@code CUBRIDDialect} of Hibernate ORM 8.1 written against the 6.6 API.
 *
 * @author Seok Jeong Il
 */
public class CUBRIDDialect extends Dialect {

	private static final DatabaseVersion MINIMUM_VERSION = DatabaseVersion.make( 10, 2 );

	private final SizeStrategy sizeStrategy = new CUBRIDSizeStrategy();

	public CUBRIDDialect() {
		this( MINIMUM_VERSION );
	}

	public CUBRIDDialect(DatabaseVersion version) {
		super( version );
	}

	public CUBRIDDialect(DialectResolutionInfo info) {
		super( info );
	}

	@Override
	protected DatabaseVersion getMinimumSupportedVersion() {
		return MINIMUM_VERSION;
	}

	// settings ~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~

	@Override
	public int getDefaultStatementBatchSize() {
		return 15;
	}

	@Override
	public boolean getDefaultNonContextualLobCreation() {
		//LOBs are always materialized, never created through the connection
		return true;
	}

	@Override
	public boolean getDefaultUseGetGeneratedKeys() {
		//the driver reports support for getGeneratedKeys() but returns a result set whose internal
		//connection and statement are unset, so the identity value is read with a select instead
		return false;
	}

	// column types ~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~

	@Override
	protected String columnType(int sqlTypeCode) {
		return switch ( sqlTypeCode ) {
			//'bit' is a fixed-length bit string that rejects boolean host variables
			case BOOLEAN, TINYINT -> "smallint";
			//'time' does not accept an explicit precision
			case TIME -> "time";
			//'timestamp' has a very limited range
			//'datetime' does not support explicit precision
			//(always 3, millisecond precision)
			case TIMESTAMP -> "datetime";
			case TIME_WITH_TIMEZONE, TIMESTAMP_WITH_TIMEZONE -> "datetimetz";
			//CUBRID has no national character LOB
			case NCLOB -> "clob";
			default -> super.columnType( sqlTypeCode );
		};
	}

	@Override
	protected String castType(int sqlTypeCode) {
		return switch ( sqlTypeCode ) {
			//CUBRID rejects an explicit binary precision on a cast target, e.g. float(53)
			case FLOAT, REAL, DOUBLE -> "double";
			default -> super.castType( sqlTypeCode );
		};
	}

	@Override
	public String castPattern(CastType from, CastType to) {
		//the native temporal-to-string cast is locale-dependent, so render ISO 8601 explicitly
		if ( to == CastType.STRING ) {
			switch ( from ) {
				case DATE:
					return "to_char(?1,'YYYY-MM-DD')";
				case TIME:
					return "to_char(?1,'HH24:MI:SS')";
				case TIMESTAMP:
					return "to_char(?1,'YYYY-MM-DD HH24:MI:SS.FF')";
			}
		}
		return super.castPattern( from, to );
	}

	@Override
	protected void registerColumnTypes(TypeContributions typeContributions, ServiceRegistry serviceRegistry) {
		super.registerColumnTypes( typeContributions, serviceRegistry );
		final DdlTypeRegistry ddlTypeRegistry = typeContributions.getTypeConfiguration().getDdlTypeRegistry();

		ddlTypeRegistry.addDescriptor( new DdlTypeImpl( UUID, "varchar(36)", this ) );
		ddlTypeRegistry.addDescriptor( new DdlTypeImpl( JSON, "json", this ) );
		ddlTypeRegistry.addDescriptor( new BinaryFloatCastAsDouble( this ) );

		//CUBRID has no 'binary' nor 'varbinary', but 'bit' is
		//intended to be used for binary data (unfortunately the
		//length parameter is measured in bits, not bytes)
		ddlTypeRegistry.addDescriptor( new DdlTypeImpl( BINARY, "bit($l)", this ) );
		ddlTypeRegistry.addDescriptor(
				CapacityDependentDdlType.builder(
								VARBINARY,
								CapacityDependentDdlType.LobKind.BIGGEST_LOB,
								columnType( BLOB ),
								this
						)
						.withTypeCapacity( getMaxVarbinaryLength(), "bit varying($l)" )
						.build()
		);
	}

	/**
	 * Keeps the binary-to-decimal precision conversion for DDL, but casts to {@code double},
	 * since CUBRID rejects a large explicit precision such as {@code float(53)}.
	 */
	private static class BinaryFloatCastAsDouble extends BinaryFloatDdlType {

		BinaryFloatCastAsDouble(Dialect dialect) {
			super( dialect );
		}

		@Override
		public String getCastTypeName(JdbcType jdbcType, JavaType<?> javaType) {
			return "double";
		}

		@Override
		public String getCastTypeName(
				JdbcType jdbcType,
				JavaType<?> javaType,
				Long length,
				Integer precision,
				Integer scale) {
			return "double";
		}
	}

	@Override
	public SizeStrategy getSizeStrategy() {
		return sizeStrategy;
	}

	private class CUBRIDSizeStrategy extends SizeStrategyImpl {
		@Override
		public Size resolveSize(
				JdbcType jdbcType,
				JavaType<?> javaType,
				Integer precision,
				Integer scale,
				Long length) {
			final Size size = super.resolveSize( jdbcType, javaType, precision, scale, length );
			final JdbcType elementJdbcType = jdbcType instanceof ArrayJdbcType arrayJdbcType
					? arrayJdbcType.getElementJdbcType()
					: jdbcType;
			//CUBRID measures 'bit'/'bit varying' length in bits, so scale the byte length up to bits
			final int ddlTypeCode = elementJdbcType.getDdlTypeCode();
			if ( ( ddlTypeCode == BINARY || ddlTypeCode == VARBINARY || ddlTypeCode == LONGVARBINARY )
					&& size.getLength() != null ) {
				size.setLength( size.getLength() * 8 );
			}
			return size;
		}
	}

	@Override
	public int getMaxVarcharLength() {
		return 1_073_741_823;
	}

	@Override
	public int getMaxVarbinaryLength() {
		return 1_073_741_823;
	}

	@Override
	public int getDefaultTimestampPrecision() {
		return 3;
	}

	//no @Override, since 6.6.12 does not have this method yet
	public int getMaxTimestampPrecision() {
		return 3;
	}

	@Override
	public boolean doesRoundTemporalOnOverflow() {
		//CUBRID truncates the sub-millisecond part rather than rounding it
		return false;
	}

	@Override
	public long getFractionalSecondPrecisionInNanos() {
		return 1_000_000; //milliseconds
	}

	@Override
	public int getFloatPrecision() {
		return 21; // -> 7 decimal digits
	}

	// JDBC types ~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~

	@Override
	public void contributeTypes(TypeContributions typeContributions, ServiceRegistry serviceRegistry) {
		super.contributeTypes( typeContributions, serviceRegistry );
		final TypeConfiguration typeConfiguration = typeContributions.getTypeConfiguration();
		final JdbcTypeRegistry jdbcTypeRegistry = typeConfiguration.getJdbcTypeRegistry();

		//the driver has no stream-based LOB binding, so materialize BLOB/CLOB to byte[]/String
		jdbcTypeRegistry.addDescriptor( Types.BLOB, BlobJdbcType.MATERIALIZED );
		jdbcTypeRegistry.addDescriptor( Types.CLOB, CUBRIDClobJdbcType.INSTANCE );
		jdbcTypeRegistry.addDescriptor( Types.NCLOB, CUBRIDClobJdbcType.INSTANCE );
		jdbcTypeRegistry.addDescriptor( JSON, MySQLCastingJsonJdbcType.INSTANCE );

		//CUBRID has no native UUID and its driver cannot bind one to 'bit varying', so store the
		//canonical 36-character text form
		typeContributions.contributeJdbcType( VarcharUUIDJdbcType.INSTANCE );

		//setNull() ignores the given SQL type, and this avoids the unimplemented getParameterMetaData()
		final JavaType<Object> objectJavaType = typeConfiguration.getJavaTypeRegistry().getDescriptor( Object.class );
		typeContributions.contributeJdbcType( NullJdbcType.INSTANCE );
		typeContributions.contributeJdbcType( ObjectNullAsNullTypeJdbcType.INSTANCE );
		typeContributions.contributeType( new NullType( NullJdbcType.INSTANCE, objectJavaType ) );
		typeContributions.contributeType(
				new JavaObjectType( ObjectNullAsNullTypeJdbcType.INSTANCE, objectJavaType ) );
	}

	@Override
	public JdbcType resolveSqlTypeDescriptor(
			String columnTypeName,
			int jdbcTypeCode,
			int precision,
			int scale,
			JdbcTypeRegistry jdbcTypeRegistry) {
		if ( jdbcTypeCode == Types.BIT ) {
			return jdbcTypeRegistry.getDescriptor( Types.BOOLEAN );
		}
		return super.resolveSqlTypeDescriptor( columnTypeName, jdbcTypeCode, precision, scale, jdbcTypeRegistry );
	}

	@Override
	public int getPreferredSqlTypeCodeForBoolean() {
		//'bit' here is the JDBC type code, not CUBRID's fixed-length bit string:
		//it keeps the boolean JdbcType, which SMALLINT would replace, and the column stays smallint
		return Types.BIT;
	}

	@Override
	public boolean useInputStreamToInsertBlob() {
		//the CUBRID JDBC driver has no stream-based LOB binding
		return false;
	}

	@Override
	public boolean useConnectionToCreateLob() {
		return false;
	}

	@Override
	public boolean supportsLobValueChangePropagation() {
		//a LOB read from the database is a materialized copy, so it cannot be changed in place
		return false;
	}

	@Override
	public NationalizationSupport getNationalizationSupport() {
		//CUBRID has no nvarchar/nclob, so nationalized types map to the regular varchar/clob
		return NationalizationSupport.IMPLICIT;
	}

	@Override
	public TimeZoneSupport getTimeZoneSupport() {
		//the CUBRID JDBC driver has no java.time support, so route temporal binding
		//through java.sql.Timestamp by normalizing to the JDBC timezone
		return TimeZoneSupport.NORMALIZE;
	}

	@Override
	public AggregateSupport getAggregateSupport() {
		return CUBRIDAggregateSupport.INSTANCE;
	}

	// identifiers ~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~

	private static final String[] KEYWORDS = {
			"ABSOLUTE", "ACCESS", "ACTION", "ADD_MONTHS", "AFTER", "ALIAS", "ASC", "ASSERTION", "ATTACH",
			"ATTRIBUTE", "AVG", "BEFORE", "BIT", "BIT_LENGTH", "BOOLEAN", "BREADTH", "CASCADE", "CATALOG",
			"CHANGE", "CLASS", "CLASSES", "COALESCE", "CONNECTION", "CONNECT_BY_ISCYCLE", "CONNECT_BY_ISLEAF",
			"CONNECT_BY_ROOT", "CONSTRAINTS", "CONVERT", "COUNT", "CURRENT_DATETIME", "DATA", "DATABASE",
			"DATETIME", "DAY_HOUR", "DAY_MILLISECOND", "DAY_MINUTE", "DAY_SECOND", "DEFERRABLE", "DEFERRED",
			"DEPTH", "DESC", "DESCRIPTOR", "DIAGNOSTICS", "DICTIONARY", "DIFFERENCE", "DISTINCTROW", "DIV",
			"DOMAIN", "DUPLICATE", "ELSEIF", "EQUALS", "EVALUATE", "EXCEPTION", "EXTRACT", "FILE", "FIRST",
			"FOUND", "GENERAL", "GO", "GOTO", "HOUR_MILLISECOND", "HOUR_MINUTE", "HOUR_SECOND", "IGNORE",
			"INDEX", "INHERIT", "INITIALLY", "INTERSECTION", "ISOLATION", "JSON", "KEY", "LAST", "LESS",
			"LEVEL", "LIMIT", "LIST", "LOCAL_TRANSACTION_ID", "LOWER", "MAX", "MILLISECOND", "MIN",
			"MINUTE_MILLISECOND", "MINUTE_SECOND", "MOD", "MODIFY", "MULTISET_OF", "NA", "NAMES", "NEXT",
			"NULLIF", "OBJECT", "OCTET_LENGTH", "OFF", "OID", "OPTIMIZATION", "OPTION", "PARAMETERS",
			"PARTIAL", "POSITION", "PRESERVE", "PRIOR", "PRIVILEGES", "QUERY", "READ", "RELATIVE", "RENAME",
			"REPLACE", "RESTRICT", "ROLE", "ROUTINE", "ROWNUM", "SCHEMA", "SECOND_MILLISECOND", "SECTION",
			"SEQUENCE", "SEQUENCE_OF", "SERIALIZABLE", "SESSION", "SESSION_USER", "SETEQ", "SET_OF", "SHARED",
			"SIBLINGS", "SIZE", "SQLCODE", "SQLERROR", "STATISTICS", "STRING", "SUBCLASS", "SUBSET",
			"SUBSETEQ", "SUBSTRING", "SUM", "SUPERCLASS", "SUPERSET", "SUPERSETEQ", "SYSDATE", "SYSDATETIME",
			"SYSTIME", "SYS_CONNECT_BY_PATH", "SYS_DATE", "SYS_DATETIME", "SYS_TIME", "SYS_TIMESTAMP",
			"SYS_USER", "TEMPORARY", "TEST", "TIMEZONE", "TRANSACTION", "TRANSLATE", "TRIM", "TRUNCATE",
			"UNDER", "UPPER", "USAGE", "USE", "UTIME", "VARIABLE", "VCLASS", "VIEW", "WORK", "WRITE", "XOR",
			"YEAR_MONTH", "ZONE"
	};

	@Override
	protected void registerDefaultKeywords() {
		super.registerDefaultKeywords();
		for ( String keyword : KEYWORDS ) {
			registerKeyword( keyword );
		}
	}

	@Override
	public IdentifierHelper buildIdentifierHelper(IdentifierHelperBuilder builder, DatabaseMetaData dbMetaData)
			throws SQLException {
		//must precede super: applyReservedWords() silently discards every word while this flag is false,
		//and the caller seeds it from a setting that defaults to false
		builder.setAutoQuoteKeywords( true );
		super.buildIdentifierHelper( builder, dbMetaData );

		//must follow super: super initializes both strategies from the JDBC metadata, and the casing
		//CUBRID's DatabaseMetaData reports does not match how it actually stores identifiers
		builder.setUnquotedCaseStrategy( IdentifierCaseStrategy.LOWER );
		builder.setQuotedCaseStrategy( IdentifierCaseStrategy.LOWER );
		return builder.build();
	}

	@Override
	public NameQualifierSupport getNameQualifierSupport() {
		return NameQualifierSupport.NONE;
	}

	@Override
	public SchemaNameResolver getSchemaNameResolver() {
		//the released CUBRID JDBC driver throws from Connection.getSchema(), and names are never
		//qualified with a schema anyway
		return (connection, dialect) -> null;
	}

	@Override
	public int getMaxIdentifierLength() {
		//the driver metadata reports 254, but CUBRID rejects a class name over 222 bytes
		return 222;
	}

	// DDL ~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~

	@Override
	public boolean canCreateSchema() {
		return false;
	}

	@Override
	public boolean supportsColumnCheck() {
		return false;
	}

	@Override
	public boolean supportsTableCheck() {
		return false;
	}

	@Override
	public boolean supportsIfExistsBeforeTableName() {
		return true;
	}

	@Override
	public String getDropForeignKeyString() {
		return "drop foreign key";
	}

	@Override
	public String getDropUniqueKeyString() {
		return "drop index";
	}

	@Override
	public boolean qualifyIndexName() {
		return false;
	}

	@Override
	public boolean supportsAlterColumnType() {
		return true;
	}

	//CUBRID cannot change only the column type, so emit the full column definition
	@Override
	public String getAlterColumnTypeString(String columnName, String columnType, String columnDefinition) {
		return "modify column " + columnName + " " + columnDefinition.trim();
	}

	@Override
	public IdentityColumnSupport getIdentityColumnSupport() {
		return CUBRIDIdentityColumnSupport.INSTANCE;
	}

	@Override
	public SequenceSupport getSequenceSupport() {
		return CUBRIDSequenceSupport.INSTANCE;
	}

	@Override
	public String getQuerySequencesString() {
		return "select * from db_serial";
	}

	@Override
	public SequenceInformationExtractor getSequenceInformationExtractor() {
		return CUBRIDSequenceInformationExtractor.INSTANCE;
	}

	// HQL functions ~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~

	@Override
	public void initializeFunctionRegistry(FunctionContributions functionContributions) {
		super.initializeFunctionRegistry( functionContributions );

		final TypeConfiguration typeConfiguration = functionContributions.getTypeConfiguration();
		final BasicTypeRegistry basicTypeRegistry = typeConfiguration.getBasicTypeRegistry();
		final SqmFunctionRegistry functionRegistry = functionContributions.getFunctionRegistry();
		final CommonFunctionFactory functionFactory = new CommonFunctionFactory( functionContributions );
		functionFactory.trim2();
		functionFactory.space();
		functionFactory.reverse();
		functionFactory.repeat();
		functionFactory.crc32();
		functionFactory.cot();
		functionFactory.log2();
		functionFactory.log10();
		functionFactory.pi();
		//CUBRID's rand() returns an integer; drand() returns a double in [0,1) like HQL rand()
		functionRegistry.namedDescriptorBuilder( "rand", "drand" )
				.setArgumentCountBetween( 0, 1 )
				.setInvariantType( basicTypeRegistry.resolve( StandardBasicTypes.DOUBLE ) )
				.setUseParenthesesWhenNoArgs( true )
				.register();
		functionFactory.radians();
		functionFactory.degrees();
		functionFactory.systimestamp();
		functionFactory.localtimeLocaltimestamp();
		functionFactory.hourMinuteSecond();
		functionFactory.yearMonthDay();
		functionFactory.dayofweekmonthyear();
		functionFactory.lastDay();
		functionFactory.weekQuarter();
		//octet_length()/bit_length() only accept character or bit strings, so measure a LOB with clob_length()
		functionFactory.octetLength_pattern( "octet_length(?1)", "clob_length(?1)" );
		functionFactory.bitLength_pattern( "bit_length(?1)", "clob_length(?1)*8" );
		functionFactory.md5();
		//to_char pads day and month names and rejects a DATE with time fields, so format with date_format
		functionRegistry.register( "format", new CUBRIDFormatFunction( typeConfiguration ) );
		//the native trunc() truncates dates only to day granularity, so emulate datetime truncation
		//down to second by formatting via date_format and parsing back with str_to_date
		functionRegistry.register(
				"trunc",
				new TruncFunction(
						"trunc(?1)",
						"trunc(?1,?2)",
						TruncFunction.DatetimeTrunc.FORMAT,
						"str_to_date",
						typeConfiguration
				)
		);
		functionRegistry.registerAlternateKey( "truncate", "trunc" );
		functionFactory.toCharNumberDateTimestamp();
		functionFactory.substr();
		//also natively supports ANSI-style substring()
		functionFactory.instr();
		functionFactory.translate();
		functionFactory.ceiling_ceil();
		functionFactory.sha1();
		functionFactory.sha2();
		functionFactory.ascii();
		functionFactory.char_chr();
		functionFactory.position();
		functionFactory.insert();
		functionFactory.nowCurdateCurtime();
		functionFactory.makedateMaketime();
		//bit_and/or/xor are aggregates rather than the scalar two-argument form HQL bitand(x,y) needs,
		//and there is no bit_not, so use the &|^~ operators
		functionFactory.bitandorxornot_operator();
		functionFactory.median();
		functionFactory.stddev();
		functionFactory.stddevPopSamp();
		functionFactory.variance();
		functionFactory.varPopSamp();
		functionFactory.datediff();
		functionFactory.adddateSubdateAddtimeSubtime();
		functionFactory.addMonths();
		functionFactory.monthsBetween();
		functionFactory.rownumInstOrderbyGroupbyNum();
		functionFactory.windowFunctions();
		functionFactory.hypotheticalOrderedSetAggregates_windowEmulation();

		//CUBRID rejects extract(millisecond from <time>), so handle the TIME case separately
		functionRegistry.register( "extract", new CUBRIDExtractFunction( this, typeConfiguration ) );

		//the base maps local_time to CUBRID's localtime, which is a DATETIME rather than a TIME,
		//so a time=local_time comparison fails; current_time is a real TIME
		functionRegistry.noArgsBuilder( "local_time", "current_time" )
				.setInvariantType( basicTypeRegistry.resolve( StandardBasicTypes.LOCAL_TIME ) )
				.setUseParenthesesWhenNoArgs( false )
				.register();
	}

	// dates and times ~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~

	@Override
	public boolean supportsCurrentTimestampSelection() {
		return true;
	}

	@Override
	public String getCurrentTimestampSelectString() {
		return "select now()";
	}

	@Override
	public boolean isCurrentTimestampSelectStringCallable() {
		return false;
	}

	@Override
	public String currentTimestamp() {
		//current_timestamp is a second-precision TIMESTAMP; sys_datetime is a millisecond-precision
		//DATETIME, matching how TIMESTAMP columns are mapped
		return "sys_datetime";
	}

	@Override
	public void appendDatetimeFormat(SqlAppender appender, String format) {
		//CUBRID's date_format() and time_format() take MySQL's specifiers, plus %TZH, %TZM and %TZR for zones
		appender.appendSql(
				MySQLDialect.datetimeFormat( format )
						.replace( "xxx", "%TZH:%TZM" )
						.replace( "xx", "%TZH%TZM" )
						.replace( "x", "%TZH" )
						.replace( "ZZZ", "%TZH%TZM" )
						.replace( "ZZ", "%TZH%TZM" )
						.replace( "Z", "%TZH%TZM" )
						.replace( "zzz", "%TZR" )
						.replace( "zz", "%TZR" )
						.replace( "z", "%TZR" )
						.result()
		);
	}

	@Override
	public void appendDateTimeLiteral(
			SqlAppender appender,
			TemporalAccessor temporalAccessor,
			TemporalType precision,
			TimeZone jdbcTimeZone) {
		switch ( precision ) {
			case DATE:
				appender.appendSql( "date '" );
				appendAsDate( appender, temporalAccessor );
				appender.appendSql( '\'' );
				break;
			case TIME:
				appender.appendSql( "time '" );
				appendAsLocalTime( appender, temporalAccessor );
				appender.appendSql( '\'' );
				break;
			case TIMESTAMP:
				if ( temporalAccessor instanceof ZonedDateTime zonedDateTime ) {
					temporalAccessor = zonedDateTime.toOffsetDateTime();
				}
				appender.appendSql( "datetime '" );
				appendAsTimestampWithMicros(
						appender,
						temporalAccessor,
						supportsTemporalLiteralOffset(),
						jdbcTimeZone,
						false
				);
				appender.appendSql( '\'' );
				break;
			default:
				throw new IllegalArgumentException();
		}
	}

	@Override
	public void appendDateTimeLiteral(SqlAppender appender, Date date, TemporalType precision, TimeZone jdbcTimeZone) {
		switch ( precision ) {
			case DATE:
				appender.appendSql( "date '" );
				appendAsDate( appender, date );
				appender.appendSql( '\'' );
				break;
			case TIME:
				appender.appendSql( "time '" );
				appendAsLocalTime( appender, date );
				appender.appendSql( '\'' );
				break;
			case TIMESTAMP:
				appender.appendSql( "datetime '" );
				appendAsTimestampWithMicros( appender, date, jdbcTimeZone );
				appender.appendSql( '\'' );
				break;
			default:
				throw new IllegalArgumentException();
		}
	}

	@Override
	public void appendDateTimeLiteral(
			SqlAppender appender,
			Calendar calendar,
			TemporalType precision,
			TimeZone jdbcTimeZone) {
		switch ( precision ) {
			case DATE:
				appender.appendSql( "date '" );
				appendAsDate( appender, calendar );
				appender.appendSql( '\'' );
				break;
			case TIME:
				appender.appendSql( "time '" );
				appendAsLocalTime( appender, calendar );
				appender.appendSql( '\'' );
				break;
			case TIMESTAMP:
				appender.appendSql( "datetime '" );
				appendAsTimestampWithMillis( appender, calendar, jdbcTimeZone );
				appender.appendSql( '\'' );
				break;
			default:
				throw new IllegalArgumentException();
		}
	}

	@Override
	public void appendUUIDLiteral(SqlAppender appender, UUID literal) {
		//CUBRID has no uuid type, so render the text form rather than cast(... as uuid)
		appender.appendSql( '\'' );
		appender.appendSql( literal.toString() );
		appender.appendSql( '\'' );
	}

	/**
	 * CUBRID supports a limited list of temporal fields in the extract() function, but we can emulate
	 * some of them by using the appropriate named functions instead of extract().
	 * <p>
	 * In addition, the field {@link TemporalUnit#SECOND} is redefined to include milliseconds.
	 */
	@Override
	public String extractPattern(TemporalUnit unit) {
		return switch ( unit ) {
			case SECOND -> "(second(?2)+extract(millisecond from ?2)/1e3)";
			case DAY_OF_WEEK -> "dayofweek(?2)";
			case DAY_OF_MONTH -> "dayofmonth(?2)";
			case DAY_OF_YEAR -> "dayofyear(?2)";
			case WEEK -> "week(?2,3)"; //mode 3 is the ISO week
			//CUBRID has no 'epoch' field
			case EPOCH -> "unix_timestamp(?2)";
			default -> "?1(?2)";
		};
	}

	@Override
	public String timestampaddPattern(TemporalUnit unit, TemporalType temporalType, IntervalType intervalType) {
		if ( temporalType == TemporalType.TIME ) {
			final String seconds = intervalInSeconds( unit );
			if ( seconds != null ) {
				//adddate() rejects a 'time' operand, so add in seconds and wrap back into a single day
				return "sec_to_time(((time_to_sec(?3)+" + seconds + ") mod 86400+86400) mod 86400)";
			}
		}
		return switch ( unit ) {
			case NANOSECOND -> "adddate(?3,interval (?2)/1e6 millisecond)";
			case NATIVE -> "adddate(?3,interval ?2 millisecond)";
			//'interval <n> second' takes whole seconds, so scale to milliseconds to keep the fraction
			case SECOND -> "adddate(?3,interval (?2)*1e3 millisecond)";
			default -> "adddate(?3,interval ?2 ?1)";
		};
	}

	private static String intervalInSeconds(TemporalUnit unit) {
		return switch ( unit ) {
			case NANOSECOND -> "(?2)/1e9";
			case NATIVE -> "(?2)/1e3";
			case SECOND -> "(?2)";
			case MINUTE -> "(?2)*60";
			case HOUR -> "(?2)*3600";
			default -> null;
		};
	}

	@Override
	public String timestampdiffPattern(TemporalUnit unit, TemporalType fromTemporalType, TemporalType toTemporalType) {
		return switch ( unit ) {
			//note: datediff() is backwards on CUBRID
			case DAY -> "datediff(?3,?2)";
			case YEAR -> "(year(?3)-year(?2))";
			case MONTH -> "((year(?3)-year(?2))*12+(month(?3)-month(?2)))";
			case QUARTER -> "(((year(?3)-year(?2))*12+(month(?3)-month(?2)))/3)";
			case WEEK -> "(datediff(?3,?2)/7)";
			case HOUR -> "(" + wholeSecondDiff( fromTemporalType, toTemporalType ) + "/3600)";
			case MINUTE -> "(" + wholeSecondDiff( fromTemporalType, toTemporalType ) + "/60)";
			case SECOND -> wholeSecondDiff( fromTemporalType, toTemporalType );
			case NATIVE -> "(" + wholeSecondDiff( fromTemporalType, toTemporalType ) + "*1e3"
					+ millisecondDiff( fromTemporalType, toTemporalType ) + ")";
			case NANOSECOND -> "(cast((" + wholeSecondDiff( fromTemporalType, toTemporalType ) + "*1e3"
					+ millisecondDiff( fromTemporalType, toTemporalType ) + ") as bigint)*1000000)";
			default -> throw new SemanticException( "unsupported temporal unit for CUBRID: " + unit );
		};
	}

	/**
	 * Renders the difference in whole seconds between {@code ?2} (from) and {@code ?3} (to) without
	 * {@code timediff()}, which is limited to CUBRID's 24-hour TIME range. The whole-day part comes from
	 * {@code datediff()} and the time-of-day part from {@code time_to_sec()}; each is omitted for an
	 * operand that carries no date (a TIME) or no time (a DATE), since those functions reject such a value.
	 */
	private static String wholeSecondDiff(TemporalType fromTemporalType, TemporalType toTemporalType) {
		final boolean spansWholeDays = fromTemporalType != TemporalType.TIME && toTemporalType != TemporalType.TIME;
		final boolean toHasTimeOfDay = toTemporalType != TemporalType.DATE;
		final boolean fromHasTimeOfDay = fromTemporalType != TemporalType.DATE;
		final StringBuilder pattern = new StringBuilder( "(" );
		String separator = "";
		if ( spansWholeDays ) {
			//note: datediff() is backwards on CUBRID and ignores the time component
			pattern.append( "cast(datediff(?3,?2) as bigint)*86400" );
			separator = "+";
		}
		if ( toHasTimeOfDay ) {
			pattern.append( separator ).append( "time_to_sec(?3)" );
		}
		if ( fromHasTimeOfDay ) {
			if ( pattern.length() == 1 ) {
				pattern.append( "0" );
			}
			pattern.append( "-time_to_sec(?2)" );
		}
		return pattern.append( ")" ).toString();
	}

	/**
	 * Renders the sub-second part of the difference between {@code ?2} (from) and {@code ?3} (to) in
	 * milliseconds. CUBRID rejects {@code extract(millisecond)} on a TIMESTAMP, so each operand is cast to
	 * DATETIME first; a TIME is left out because CUBRID's TIME has no sub-second digits to contribute.
	 */
	private static String millisecondDiff(TemporalType fromTemporalType, TemporalType toTemporalType) {
		final StringBuilder pattern = new StringBuilder();
		if ( toTemporalType != TemporalType.TIME ) {
			pattern.append( "+extract(millisecond from cast(?3 as datetime))" );
		}
		if ( fromTemporalType != TemporalType.TIME ) {
			pattern.append( "-extract(millisecond from cast(?2 as datetime))" );
		}
		return pattern.toString();
	}

	// queries ~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~

	@Override
	public SqlAstTranslatorFactory getSqlAstTranslatorFactory() {
		return new StandardSqlAstTranslatorFactory() {
			@Override
			protected <T extends JdbcOperation> SqlAstTranslator<T> buildTranslator(
					SessionFactoryImplementor sessionFactory, Statement statement) {
				return new CUBRIDSqlAstTranslator<>( sessionFactory, statement );
			}
		};
	}

	@Override
	public LimitHandler getLimitHandler() {
		return LimitLimitHandler.INSTANCE;
	}

	@Override
	public NullOrdering getNullOrdering() {
		return NullOrdering.SMALLEST;
	}

	@Override
	public boolean supportsLockTimeouts() {
		return false;
	}

	@Override
	public boolean supportsExistsInSelect() {
		return false;
	}

	@Override
	public boolean supportsOffsetInSubquery() {
		return true;
	}

	@Override
	public boolean supportsLateral() {
		return true;
	}

	@Override
	public boolean supportsRecursiveCTE() {
		return true;
	}

	@Override
	public boolean supportsNonQueryWithCTE() {
		return true;
	}

	@Override
	public boolean supportsWindowFunctions() {
		return true;
	}

	@Override
	public boolean supportsPartitionBy() {
		return true;
	}

	@Override
	public boolean supportsTupleDistinctCounts() {
		return false;
	}

	@Override
	public boolean supportsValuesList() {
		return true;
	}

	@Override
	public FunctionalDependencyAnalysisSupport getFunctionalDependencyAnalysisSupport() {
		//CUBRID does not analyze functional dependency, but by default (only_full_group_by=no)
		//it accepts columns that are not in the group by clause
		return FunctionalDependencyAnalysisSupportImpl.TABLE_GROUP_AND_CONSTANTS;
	}

	@Override
	public int getParameterCountLimit() {
		//CUBRID rejects an expression nested beyond 400 levels. Before 11.0 there is no row value
		//constructor, so core emulates a multi-key batch as one 'or' per key tuple; this bound
		//keeps a two-column key at 250 tuples, safely under the limit
		return 500;
	}

	@Override
	public String getDual() {
		return "db_root";
	}

	@Override
	public String getFromDualForSelectOnly() {
		return " from " + getDual();
	}

	// updates and deletes ~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~

	@Override
	public boolean supportsTemporaryTables() {
		return false;
	}

	@Override
	public boolean supportsFromClauseInUpdate() {
		return true;
	}

	@Override
	public DmlTargetColumnQualifierSupport getDmlTargetColumnQualifierSupport() {
		//a joined DELETE/UPDATE requires the table alias to qualify columns
		return DmlTargetColumnQualifierSupport.TABLE_ALIAS;
	}

	// errors ~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~

	@Override
	public SQLExceptionConversionDelegate buildSQLExceptionConversionDelegate() {
		//CUBRID exposes no SQLState for constraint violations, so classify on the server error code
		return (sqlException, message, sql) -> switch ( extractErrorCode( sqlException ) ) {
			case -670, -886, -564 -> new ConstraintViolationException( message, sqlException, sql,
					ConstraintViolationException.ConstraintKind.UNIQUE,
					getViolatedConstraintNameExtractor().extractConstraintName( sqlException ) );
			//foreign key and not null
			case -922, -924, -631, -225 -> new ConstraintViolationException( message, sqlException, sql,
					getViolatedConstraintNameExtractor().extractConstraintName( sqlException ) );
			case -493 -> new SQLGrammarException( message, sqlException, sql );
			//the deadlock victim
			case -72 -> new LockAcquisitionException( message, sqlException, sql );
			//"Has been interrupted.", as when the query timeout cuts a statement short
			case -4 -> new QueryTimeoutException( message, sqlException, sql );
			default -> null;
		};
	}

	@Override
	public ViolatedConstraintNameExtractor getViolatedConstraintNameExtractor() {
		return VIOLATED_CONSTRAINT_NAME_EXTRACTOR;
	}

	//the constraint name is only in the message text, so parse it out by template (English, best-effort)
	private static final ViolatedConstraintNameExtractor VIOLATED_CONSTRAINT_NAME_EXTRACTOR =
			new TemplatedViolatedConstraintNameExtractor( sqle -> switch ( extractErrorCode( sqle ) ) {
				case -670, -886, -564 -> extractUsingTemplate( "INDEX ", "(", sqle.getMessage() );
				case -922, -924 -> extractUsingTemplate( "foreign key '", "'", sqle.getMessage() );
				default -> null;
			} );
}
