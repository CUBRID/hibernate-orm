package org.cubrid.sample;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import jakarta.persistence.EntityManagerFactory;

import org.hibernate.engine.spi.SessionFactoryImplementor;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringJUnitConfig(JpaConfiguration.class)
class NoticeRepositoryTest {

	@Autowired
	EntityManagerFactory entityManagerFactory;

	@Autowired
	NoticeRepository notices;

	@BeforeEach
	void deleteAll() {
		notices.deleteAllInBatch();
	}

	@Test
	void cubridDialectIsUsed() {
		assertEquals(
				"org.cubrid.hibernate.dialect.CUBRIDDialect",
				entityManagerFactory.unwrap( SessionFactoryImplementor.class )
						.getJdbcServices().getDialect().getClass().getName()
		);
	}

	@Test
	void everyColumnIsReadBackAsSaved() {
		final Notice notice = new Notice( "점검 안내" );
		notice.content = "내용".repeat( 5_000 );
		notice.date = LocalDate.of( 2026, 12, 16 );
		notice.pinned = true;
		notice.createdAt = LocalDateTime.of( 2026, 12, 16, 10, 20, 30, 456_000_000 );
		notices.save( notice );

		final Notice found = notices.findById( notice.id ).orElseThrow();
		assertEquals( notice.title, found.title );
		assertEquals( notice.content, found.content );
		assertEquals( notice.date, found.date );
		assertTrue( found.pinned );
		assertEquals( notice.createdAt, found.createdAt );
	}

	@Test
	void aPageComesWithTheTotalCount() {
		for ( int i = 1; i <= 5; i++ ) {
			final Notice notice = new Notice( "N" + i );
			notice.pinned = i != 3;
			notices.save( notice );
		}

		final Page<Notice> page = notices.findByPinnedTrue( PageRequest.of( 1, 2, Sort.by( "title" ) ) );

		assertEquals( 4, page.getTotalElements() );
		assertEquals( List.of( "N4", "N5" ), page.map( notice -> notice.title ).getContent() );
	}

	@Test
	void aDuplicateKeyIsReportedAsSuch() {
		notices.save( new Notice( "N" ) );

		assertThrows( DataIntegrityViolationException.class, () -> notices.save( new Notice( "N" ) ) );
	}
}
