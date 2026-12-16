package org.cubrid.sample;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.LockModeType;

import org.hibernate.engine.spi.SessionFactoryImplementor;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

@SpringBootTest
class ItemRepositoryTest {

	@Autowired
	EntityManagerFactory entityManagerFactory;

	@Autowired
	EntityManager entityManager;

	@Autowired
	TransactionTemplate transaction;

	@Autowired
	ItemRepository items;

	@BeforeEach
	void deleteAll() {
		items.deleteAllInBatch();
	}

	@Test
	void cubridDialectIsUsed() {
		assertThat( entityManagerFactory.unwrap( SessionFactoryImplementor.class )
				.getJdbcServices().getDialect().getClass().getName() )
				.isEqualTo( "org.cubrid.hibernate.dialect.CUBRIDDialect" );
	}

	@Test
	void everyColumnIsReadBackAsSaved() {
		final Item item = new Item( "A" );
		item.price = new BigDecimal( "1234.50" );
		item.active = true;
		item.status = Item.Status.ON_SALE;
		item.date = LocalDate.of( 2026, 12, 16 );
		item.level = 3;
		item.value = "값";
		item.opensAt = LocalTime.of( 9, 30 );
		item.updatedAt = LocalDateTime.of( 2026, 12, 16, 10, 20, 30, 456_000_000 );
		item.createdAt = Instant.parse( "2026-12-16T01:02:03.456Z" );
		item.externalId = UUID.randomUUID();
		item.description = "설명".repeat( 5_000 );
		item.image = new byte[] { 1, 2, 3 };
		items.save( item );

		assertThat( items.findById( item.id ).orElseThrow() ).usingRecursiveComparison().isEqualTo( item );
	}

	@Test
	void emptyColumnsAreReadBackAsNull() {
		final Item item = items.save( new Item( "A" ) );

		assertThat( items.findById( item.id ).orElseThrow() ).usingRecursiveComparison().isEqualTo( item );
	}

	@Test
	void aPageComesWithTheTotalCount() {
		for ( int i = 1; i <= 5; i++ ) {
			items.save( new Item( "P" + i ) );
		}

		final Page<Item> page = items.findAll( PageRequest.of( 1, 2, Sort.by( "code" ) ) );

		assertThat( page.getTotalElements() ).isEqualTo( 5 );
		assertThat( page.getContent() ).extracting( item -> item.code ).containsExactly( "P3", "P4" );
	}

	@Test
	void nullsLastIsApplied() {
		save( "unknown", null );
		save( "cheap", "1" );
		save( "expensive", "2" );

		assertThat( items.codesByPriceNullsLast() ).containsExactly( "cheap", "expensive", "unknown" );
	}

	@Test
	void rowsAreUpdatedAndDeletedInBulk() {
		final Item active = new Item( "active" );
		active.active = true;
		active.level = 1;
		items.save( active );
		items.save( new Item( "inactive" ) );

		assertThat( items.raiseLevelOfActive() ).isEqualTo( 1 );
		assertThat( items.deleteInactive() ).isEqualTo( 1 );
		assertThat( items.findAll() ).extracting( item -> item.level ).containsExactly( 2 );
	}

	@Test
	void aDuplicateKeyIsReportedAsSuch() {
		items.save( new Item( "A" ) );

		assertThatExceptionOfType( DataIntegrityViolationException.class )
				.isThrownBy( () -> items.save( new Item( "A" ) ) );
	}

	@Test
	void aRowLockedByAQueryMakesOthersWait() throws Exception {
		items.save( new Item( "A" ) );

		assertOthersWaitAfter( () -> items.findByCode( "A" ) );
	}

	@Test
	void aRowLockedAfterLoadingMakesOthersWait() throws Exception {
		final Long id = items.save( new Item( "A" ) ).id;

		assertOthersWaitAfter( () -> {
			final Item item = items.findById( id ).orElseThrow();
			entityManager.lock( item, LockModeType.PESSIMISTIC_WRITE );
		} );
	}

	private void save(String code, String price) {
		final Item item = new Item( code );
		item.price = price == null ? null : new BigDecimal( price );
		items.save( item );
	}

	private void assertOthersWaitAfter(Runnable lock) throws Exception {
		final ExecutorService executor = Executors.newSingleThreadExecutor();
		try {
			final Future<Item> other = transaction.execute( status -> {
				lock.run();
				final Future<Item> waiting =
						executor.submit( () -> transaction.execute( otherStatus -> items.findByCode( "A" ) ) );
				assertThatExceptionOfType( TimeoutException.class )
						.isThrownBy( () -> waiting.get( 2, TimeUnit.SECONDS ) );
				return waiting;
			} );
			assertThat( other.get( 20, TimeUnit.SECONDS ) ).isNotNull();
		}
		finally {
			executor.shutdownNow();
		}
	}
}
