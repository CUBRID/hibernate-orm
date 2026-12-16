package org.cubrid.hibernate.dialect;

import org.hibernate.dialect.sequence.SequenceSupport;

/**
 * Sequence support for {@link CUBRIDDialect}.
 *
 * @author Gavin King
 */
final class CUBRIDSequenceSupport implements SequenceSupport {

	static final SequenceSupport INSTANCE = new CUBRIDSequenceSupport();

	@Override
	public String getSelectSequenceNextValString(String sequenceName) {
		return sequenceName + ".next_value";
	}

	@Override
	public String getSelectSequencePreviousValString(String sequenceName) {
		return sequenceName + ".current_value";
	}

	@Override
	public String getFromDual() {
		return " from table({1}) as T(X)";
	}

	@Override
	public String getCreateSequenceString(String sequenceName) {
		return "create serial " + sequenceName;
	}

	@Override
	public String getDropSequenceString(String sequenceName) {
		return "drop serial " + sequenceName;
	}
}
