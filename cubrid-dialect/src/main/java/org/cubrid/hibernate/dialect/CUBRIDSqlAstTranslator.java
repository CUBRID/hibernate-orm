package org.cubrid.hibernate.dialect;

import java.util.List;

import org.hibernate.LockMode;
import org.hibernate.engine.spi.SessionFactoryImplementor;
import org.hibernate.internal.util.collections.Stack;
import org.hibernate.metamodel.mapping.JdbcMappingContainer;
import org.hibernate.metamodel.mapping.SqlTypedMapping;
import org.hibernate.query.sqm.ComparisonOperator;
import org.hibernate.sql.ast.Clause;
import org.hibernate.sql.ast.spi.AbstractSqlAstTranslator;
import org.hibernate.sql.ast.spi.SqlSelection;
import org.hibernate.sql.ast.tree.Statement;
import org.hibernate.sql.ast.tree.delete.DeleteStatement;
import org.hibernate.sql.ast.tree.expression.ColumnReference;
import org.hibernate.sql.ast.tree.expression.Expression;
import org.hibernate.sql.ast.tree.expression.Literal;
import org.hibernate.sql.ast.tree.expression.SqlTuple;
import org.hibernate.sql.ast.tree.expression.SqlTupleContainer;
import org.hibernate.sql.ast.tree.expression.Summarization;
import org.hibernate.sql.ast.tree.from.DerivedTableReference;
import org.hibernate.sql.ast.tree.from.NamedTableReference;
import org.hibernate.sql.ast.tree.from.TableGroup;
import org.hibernate.sql.ast.tree.insert.ConflictClause;
import org.hibernate.sql.ast.tree.insert.InsertSelectStatement;
import org.hibernate.sql.ast.tree.predicate.InListPredicate;
import org.hibernate.sql.ast.tree.predicate.InSubQueryPredicate;
import org.hibernate.sql.ast.tree.predicate.Predicate;
import org.hibernate.sql.ast.tree.select.QueryGroup;
import org.hibernate.sql.ast.tree.select.QueryPart;
import org.hibernate.sql.ast.tree.select.QuerySpec;
import org.hibernate.sql.ast.tree.select.SelectStatement;
import org.hibernate.sql.ast.tree.update.Assignment;
import org.hibernate.sql.ast.tree.update.UpdateStatement;
import org.hibernate.sql.exec.spi.JdbcOperation;
import org.hibernate.type.SqlTypes;

/**
 * A SQL AST translator for CUBRID.
 *
 * @author Christian Beikov
 */
class CUBRIDSqlAstTranslator<T extends JdbcOperation> extends AbstractSqlAstTranslator<T> {

	CUBRIDSqlAstTranslator(SessionFactoryImplementor sessionFactory, Statement statement) {
		super( sessionFactory, statement );
	}

	// paging ~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~

	@Override
	public void visitQueryGroup(QueryGroup queryGroup) {
		if ( shouldEmulateFetchClause( queryGroup ) ) {
			emulateFetchOffsetWithWindowFunctions( queryGroup, true );
		}
		else {
			super.visitQueryGroup( queryGroup );
		}
	}

	@Override
	public void visitQuerySpec(QuerySpec querySpec) {
		if ( shouldEmulateFetchClause( querySpec ) ) {
			emulateFetchOffsetWithWindowFunctions( querySpec, true );
		}
		else {
			super.visitQuerySpec( querySpec );
		}
	}

	//'limit' cannot express 'with ties' or a percentage, so emulate those with a row-numbering window
	private boolean shouldEmulateFetchClause(QueryPart queryPart) {
		//the query part being numbered is rendered again without the fetch clause
		return getQueryPartForRowNumbering() != queryPart
				&& useOffsetFetchClause( queryPart )
				&& !isRowsOnlyFetchClauseType( queryPart );
	}

	@Override
	public void visitOffsetFetchClause(QueryPart queryPart) {
		if ( !isRowNumberingCurrentQueryPart() ) {
			renderCombinedLimitClause( queryPart );
		}
	}

	// from clause ~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~

	@Override
	protected boolean renderPrimaryTableReference(TableGroup tableGroup, LockMode lockMode) {
		//CUBRID accepts a correlated derived table but not the 'lateral' keyword
		if ( tableGroup.getPrimaryTableReference() instanceof DerivedTableReference tableReference
				&& tableReference.isLateral() ) {
			tableReference.accept( this );
			return false;
		}
		return super.renderPrimaryTableReference( tableGroup, lockMode );
	}

	@Override
	protected boolean supportsWithClauseInSubquery() {
		//CUBRID accepts a WITH clause in a subquery, but not one whose CTE references the outer query,
		//so let such a CTE be inlined as a derived table instead
		return false;
	}

	// comparisons ~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~

	@Override
	protected void renderComparison(Expression lhs, ComparisonOperator operator, Expression rhs) {
		if ( isClob( lhs ) || isClob( rhs ) || isBlob( lhs ) || isBlob( rhs ) ) {
			renderLobComparison( lhs, operator, rhs );
		}
		else {
			//CUBRID has the null-safe '<=>' operator, so distinct-from needs no intersect emulation
			renderComparisonDistinctOperator( lhs, operator, rhs );
		}
	}

	//CUBRID compares a lob by locator, so two lobs holding the same content never compare equal,
	//and comparing a lob to a character or bit string is rejected outright. Read both sides by content.
	private void renderLobComparison(Expression lhs, ComparisonOperator operator, Expression rhs) {
		final boolean negated = operator == ComparisonOperator.DISTINCT_FROM;
		final String operatorText = switch ( operator ) {
			case DISTINCT_FROM, NOT_DISTINCT_FROM -> "<=>";
			default -> operator.sqlText();
		};
		if ( negated ) {
			appendSql( "not(" );
		}
		renderLobContent( lhs );
		appendSql( operatorText );
		renderLobContent( rhs );
		if ( negated ) {
			appendSql( CLOSE_PARENTHESIS );
		}
	}

	private void renderLobContent(Expression expression) {
		if ( isClob( expression ) ) {
			appendSql( "clob_to_char(" );
			expression.accept( this );
			appendSql( CLOSE_PARENTHESIS );
		}
		else if ( isBlob( expression ) ) {
			appendSql( "blob_to_bit(" );
			expression.accept( this );
			appendSql( CLOSE_PARENTHESIS );
		}
		else {
			expression.accept( this );
		}
	}

	//every code below lands in a 'clob' column on CUBRID, including the long character types
	//XML degrades to, so all of them compare by locator rather than by content
	private static boolean isClob(Expression expression) {
		final JdbcMappingContainer expressionType = expression.getExpressionType();
		if ( expressionType == null || expressionType.getJdbcTypeCount() != 1 ) {
			return false;
		}
		return switch ( expressionType.getSingleJdbcMapping().getJdbcType().getDdlTypeCode() ) {
			case SqlTypes.CLOB, SqlTypes.NCLOB, SqlTypes.SQLXML,
					SqlTypes.LONG32VARCHAR, SqlTypes.LONG32NVARCHAR -> true;
			default -> false;
		};
	}

	//a varbinary too long for 'bit varying' lands in a 'blob' column as well
	private static boolean isBlob(Expression expression) {
		final JdbcMappingContainer expressionType = expression.getExpressionType();
		if ( expressionType == null || expressionType.getJdbcTypeCount() != 1 ) {
			return false;
		}
		return switch ( expressionType.getSingleJdbcMapping().getJdbcType().getDdlTypeCode() ) {
			case SqlTypes.BLOB -> true;
			case SqlTypes.VARBINARY, SqlTypes.LONG32VARBINARY ->
					expressionType instanceof SqlTypedMapping sqlTypedMapping && sqlTypedMapping.isLob();
			default -> false;
		};
	}

	@Override
	protected void renderSelectTupleComparison(
			List<SqlSelection> lhsExpressions,
			SqlTuple tuple,
			ComparisonOperator operator) {
		emulateSelectTupleComparison( lhsExpressions, tuple.getExpressions(), operator, true );
	}

	@Override
	public void visitInListPredicate(InListPredicate inListPredicate) {
		final List<Expression> listExpressions = inListPredicate.getListExpressions();
		//CUBRID reads 'x in ((select ...))' as a list holding one scalar subquery and fails as soon as
		//the subquery returns more than one row, so render it as a plain in-subquery
		if ( listExpressions.size() == 1 && listExpressions.get( 0 ) instanceof SelectStatement subQuery ) {
			visitInSubQueryPredicate( new InSubQueryPredicate(
					inListPredicate.getTestExpression(),
					subQuery,
					inListPredicate.isNegated(),
					inListPredicate.getExpressionType()
			) );
		}
		else {
			super.visitInListPredicate( inListPredicate );
		}
	}

	@Override
	protected boolean supportsRowValueConstructorSyntax() {
		//before 11.0 CUBRID parses (a, b) as a collection literal rather than a row value
		return getDialect().getVersion().isSameOrAfter( 11, 0 );
	}

	@Override
	protected boolean supportsRowValueConstructorSyntaxInInList() {
		return supportsRowValueConstructorSyntax();
	}

	@Override
	protected boolean supportsRowValueConstructorSyntaxInQuantifiedPredicates() {
		return false;
	}

	// grouping ~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~

	@Override
	protected void renderPartitionItem(Expression expression) {
		if ( expression instanceof Literal ) {
			appendSql( "'0' || '0'" );
		}
		else if ( expression instanceof Summarization summarization ) {
			if ( summarization.getKind() == Summarization.Kind.ROLLUP ) {
				renderCommaSeparated( summarization.getGroupings() );
				appendSql( " with rollup" );
			}
			else {
				// This could theoretically be emulated by rendering all grouping variations of the query and
				// connect them via union all but that's probably pretty inefficient and would have to happen
				// on the query spec level
				throw new UnsupportedOperationException( "Summarization is not supported by DBMS!" );
			}
		}
		else {
			expression.accept( this );
		}
	}

	// insert, update and delete ~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~~

	@Override
	protected void visitInsertStatementOnly(InsertSelectStatement statement) {
		final ConflictClause conflictClause = statement.getConflictClause();
		if ( conflictClause == null
				|| conflictClause.isDoNothing() && conflictClause.getConstraintColumnNames().isEmpty() ) {
			//render a plain insert and possibly run into a unique constraint violation
			super.visitInsertStatementOnly( statement );
		}
		else {
			//'on duplicate key update' has no way to refer to the proposed row, so a do-update is a merge
			visitInsertStatementEmulateMerge( statement );
		}
	}

	@Override
	protected void renderMergeUpdateClause(List<Assignment> assignments, Predicate wherePredicate) {
		//CUBRID's merge takes the condition as a where clause of the update, not as 'when matched and'
		appendSql( " then update" );
		renderSetClause( assignments );
		visitWhereClause( wherePredicate );
	}

	@Override
	protected boolean supportsJoinsInDelete() {
		return true;
	}

	@Override
	protected void renderDeleteClause(DeleteStatement statement) {
		appendSql( "delete" );
		final Stack<Clause> clauseStack = getClauseStack();
		try {
			clauseStack.push( Clause.DELETE );
			renderTableReferenceIdentificationVariable( statement.getTargetTable() );
			if ( statement.getFromClause().getRoots().isEmpty() ) {
				appendSql( " from " );
				renderDmlTargetTableExpression( statement.getTargetTable() );
			}
			else {
				visitFromClause( statement.getFromClause() );
			}
		}
		finally {
			clauseStack.pop();
		}
	}

	@Override
	protected void renderUpdateClause(UpdateStatement updateStatement) {
		if ( updateStatement.getFromClause().getRoots().isEmpty() ) {
			super.renderUpdateClause( updateStatement );
		}
		else {
			appendSql( "update " );
			renderFromClauseSpaces( updateStatement.getFromClause() );
		}
	}

	@Override
	protected void visitSetAssignment(Assignment assignment) {
		if ( !isQualifiedAssignment() ) {
			super.visitSetAssignment( assignment );
			return;
		}
		final List<ColumnReference> columnReferences = assignment.getAssignable().getColumnReferences();
		if ( columnReferences.size() == 1 ) {
			renderQualifiedAssignmentColumn( columnReferences.get( 0 ) );
			appendSql( '=' );
			final SqlTuple assignedTuple = SqlTupleContainer.getSqlTuple( assignment.getAssignedValue() );
			if ( assignedTuple == null ) {
				assignment.getAssignedValue().accept( this );
			}
			else {
				assignedTuple.getExpressions().get( 0 ).accept( this );
			}
		}
		else {
			char separator = OPEN_PARENTHESIS;
			for ( ColumnReference columnReference : columnReferences ) {
				appendSql( separator );
				renderQualifiedAssignmentColumn( columnReference );
				separator = COMMA_SEPARATOR_CHAR;
			}
			appendSql( ")=" );
			assignment.getAssignedValue().accept( this );
		}
	}

	private void renderQualifiedAssignmentColumn(ColumnReference column) {
		column.appendColumnForWrite( this, determineColumnReferenceQualifier( column ) );
	}

	//an assigned column that another joined table has as well is ambiguous without its qualifier
	private boolean isQualifiedAssignment() {
		final Statement statement = getStatement();
		return !( statement instanceof InsertSelectStatement )
				&& ( getAffectedTableNames().size() > 1
						|| statement instanceof UpdateStatement updateStatement
								&& hasNonTrivialFromClause( updateStatement.getFromClause() ) );
	}

	@Override
	protected void renderDmlTargetTableExpression(NamedTableReference tableReference) {
		super.renderDmlTargetTableExpression( tableReference );
		if ( getClauseStack().getCurrent() != Clause.INSERT ) {
			renderTableReferenceIdentificationVariable( tableReference );
		}
	}
}
