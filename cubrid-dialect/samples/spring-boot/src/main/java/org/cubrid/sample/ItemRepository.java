package org.cubrid.sample;

import java.util.List;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

public interface ItemRepository extends JpaRepository<Item, Long> {

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	Item findByCode(String code);

	@Query("select i.code from Item i order by i.price asc nulls last")
	List<String> codesByPriceNullsLast();

	@Modifying
	@Transactional
	@Query("update Item i set i.level = i.level + 1 where i.active = true")
	int raiseLevelOfActive();

	@Modifying
	@Transactional
	@Query("delete from Item i where i.active = false")
	int deleteInactive();
}
