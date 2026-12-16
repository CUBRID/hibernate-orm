package org.cubrid.hibernate.dialect;

import org.hibernate.tool.schema.extract.internal.SequenceInformationExtractorLegacyImpl;

/**
 * Reads the sequences from {@code db_serial}, which has neither a catalog nor a schema column.
 *
 * @author Vlad Mihalcea
 */
class CUBRIDSequenceInformationExtractor extends SequenceInformationExtractorLegacyImpl {

	static final CUBRIDSequenceInformationExtractor INSTANCE = new CUBRIDSequenceInformationExtractor();

	@Override
	protected String sequenceNameColumn() {
		return "name";
	}

	@Override
	protected String sequenceCatalogColumn() {
		return null;
	}

	@Override
	protected String sequenceSchemaColumn() {
		return null;
	}

	@Override
	protected String sequenceStartValueColumn() {
		return "started";
	}

	@Override
	protected String sequenceMinValueColumn() {
		return "min_val";
	}

	@Override
	protected String sequenceMaxValueColumn() {
		return "max_val";
	}

	@Override
	protected String sequenceIncrementColumn() {
		return "increment_val";
	}
}
