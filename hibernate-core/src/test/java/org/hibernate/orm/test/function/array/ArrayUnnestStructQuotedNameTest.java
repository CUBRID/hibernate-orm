package org.hibernate.orm.test.function.array;

import java.util.List;

import org.hibernate.annotations.Struct;

import org.hibernate.testing.jdbc.SharedDriverManagerTypeCacheClearingIntegrator;
import org.hibernate.testing.orm.junit.BootstrapServiceRegistry;
import org.hibernate.testing.orm.junit.DialectFeatureChecks;
import org.hibernate.testing.orm.junit.DomainModel;
import org.hibernate.testing.orm.junit.Jira;
import org.hibernate.testing.orm.junit.RequiresDialectFeature;
import org.hibernate.testing.orm.junit.SessionFactory;
import org.hibernate.testing.orm.junit.SessionFactoryScope;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Tuple;

import static org.junit.jupiter.api.Assertions.assertEquals;

@DomainModel(annotatedClasses = {
		ArrayUnnestStructQuotedNameTest.QuotedLabelHolder.class,
		ArrayUnnestStructQuotedNameTest.QuotedLabel.class
})
@SessionFactory
@RequiresDialectFeature(feature = DialectFeatureChecks.SupportsTypedArrays.class)
@RequiresDialectFeature(feature = DialectFeatureChecks.SupportsUnnest.class)
@RequiresDialectFeature(feature = DialectFeatureChecks.SupportsStructAggregate.class)
// Clear the type cache, otherwise we might run into ORA-21700: object does not exist or is marked for delete
@BootstrapServiceRegistry(integrators = SharedDriverManagerTypeCacheClearingIntegrator.class)
@Jira("https://hibernate.atlassian.net/browse/HHH-21090")
public class ArrayUnnestStructQuotedNameTest {

	@BeforeEach
	public void prepareData(SessionFactoryScope scope) {
		scope.inTransaction( em -> em.persist( new QuotedLabelHolder(
				1L,
				List.of( new QuotedLabel( "k1", 1 ), new QuotedLabel( "k2", 2 ) )
		) ) );
	}

	@AfterEach
	public void cleanup(SessionFactoryScope scope) {
		scope.getSessionFactory().getSchemaManager().truncate();
	}

	@Test
	public void testFind(SessionFactoryScope scope) {
		scope.inSession( em -> {
			final List<QuotedLabel> labels = em.find( QuotedLabelHolder.class, 1L ).labels;
			assertEquals( 2, labels.size() );
			assertEquals( "k2", labels.get( 1 ).theString );
			assertEquals( 2, labels.get( 1 ).sortOrder );
		} );
	}

	@Test
	public void testUnnest(SessionFactoryScope scope) {
		scope.inSession( em -> {
			final List<Tuple> results = em.createQuery(
							"select l.theString, l.sortOrder " +
									"from QuotedLabelHolder e " +
									"join lateral unnest(e.labels) l " +
									"order by l.sortOrder",
							Tuple.class
					)
					.getResultList();
			assertEquals( 2, results.size() );
			assertEquals( "k1", results.get( 0 ).get( 0, String.class ) );
			assertEquals( 1, results.get( 0 ).get( 1, Integer.class ) );
			assertEquals( "k2", results.get( 1 ).get( 0, String.class ) );
			assertEquals( 2, results.get( 1 ).get( 1, Integer.class ) );
		} );
	}

	@Entity(name = "QuotedLabelHolder")
	public static class QuotedLabelHolder {
		@Id
		private Long id;
		private List<QuotedLabel> labels;

		public QuotedLabelHolder() {
		}

		public QuotedLabelHolder(Long id, List<QuotedLabel> labels) {
			this.id = id;
			this.labels = labels;
		}
	}

	@Embeddable
	@Struct(name = "quoted_label_type")
	public static class QuotedLabel {
		@Column(name = "`theString`")
		private String theString;
		@Column(name = "`order`")
		private Integer sortOrder;

		public QuotedLabel() {
		}

		public QuotedLabel(String theString, Integer sortOrder) {
			this.theString = theString;
			this.sortOrder = sortOrder;
		}
	}
}
