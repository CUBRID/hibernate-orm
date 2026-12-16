package org.cubrid.sample;

import java.time.LocalDate;
import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;

@Entity
public class Notice {

	@Id
	@GeneratedValue(strategy = GenerationType.SEQUENCE)
	Long id;

	@Column(nullable = false, unique = true)
	String title;

	@Lob
	String content;

	//a reserved word in CUBRID
	LocalDate date;

	boolean pinned;

	LocalDateTime createdAt;

	protected Notice() {
	}

	public Notice(String title) {
		this.title = title;
	}
}
