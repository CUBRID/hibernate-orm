package org.cubrid.sample;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(uniqueConstraints = @UniqueConstraint(name = "uk_item_code", columnNames = "code"))
public class Item {

	public enum Status {
		ON_SALE, SOLD_OUT
	}

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	Long id;

	@Column(nullable = false, length = 30)
	String code;

	BigDecimal price;

	boolean active;

	@Enumerated(EnumType.STRING)
	Status status;

	//date, level and value are reserved words in CUBRID
	LocalDate date;

	Integer level;

	String value;

	LocalTime opensAt;

	LocalDateTime updatedAt;

	Instant createdAt;

	UUID externalId;

	@Lob
	String description;

	@Lob
	byte[] image;

	protected Item() {
	}

	public Item(String code) {
		this.code = code;
	}
}
