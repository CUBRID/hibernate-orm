package org.hibernate.orm.test.mapping.embeddable;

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

import static org.junit.jupiter.api.Assertions.assertEquals;

// Clear the type cache, otherwise we might run into ORA-21700: object does not exist or is marked for delete
@BootstrapServiceRegistry(integrators = SharedDriverManagerTypeCacheClearingIntegrator.class)
@DomainModel(annotatedClasses = StructEmbeddableQuotedNameTest.QuotedStructHolder.class)
@SessionFactory
@RequiresDialectFeature(feature = DialectFeatureChecks.SupportsStructAggregate.class)
@Jira("https://hibernate.atlassian.net/browse/HHH-21090")
public class StructEmbeddableQuotedNameTest {

	@BeforeEach
	public void setUp(SessionFactoryScope scope) {
		scope.inTransaction( session -> session.persist( new QuotedStructHolder( 1L, new QuotedNames( "abc", 2020 ) ) ) );
	}

	@AfterEach
	public void tearDown(SessionFactoryScope scope) {
		scope.getSessionFactory().getSchemaManager().truncate();
	}

	@Test
	public void testFind(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			final QuotedNames names = session.find( QuotedStructHolder.class, 1L ).names;
			assertEquals( "abc", names.theString );
			assertEquals( 2020, names.sortOrder );
		} );
	}

	@Test
	public void testSelectMember(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			assertEquals(
					"abc",
					session.createQuery(
							"select h.names.theString from QuotedStructHolder h where h.names.sortOrder = 2020",
							String.class
					).getSingleResult()
			);
		} );
	}

	@Test
	public void testUpdateMember(SessionFactoryScope scope) {
		scope.inTransaction( session -> {
			session.createMutationQuery( "update QuotedStructHolder h set h.names.theString = :value" )
					.setParameter( "value", "def" )
					.executeUpdate();
			session.clear();
			final QuotedNames names = session.find( QuotedStructHolder.class, 1L ).names;
			assertEquals( "def", names.theString );
			assertEquals( 2020, names.sortOrder );
		} );
	}

	@Entity(name = "QuotedStructHolder")
	public static class QuotedStructHolder {
		@Id
		private Long id;
		private QuotedNames names;

		public QuotedStructHolder() {
		}

		public QuotedStructHolder(Long id, QuotedNames names) {
			this.id = id;
			this.names = names;
		}
	}

	@Embeddable
	@Struct(name = "quoted_names_type")
	public static class QuotedNames {
		@Column(name = "`theString`")
		private String theString;
		@Column(name = "`order`")
		private Integer sortOrder;

		public QuotedNames() {
		}

		public QuotedNames(String theString, Integer sortOrder) {
			this.theString = theString;
			this.sortOrder = sortOrder;
		}
	}
}
