package com.luxuryforecast.trend.competitor;

import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** A brand a user tracks. {@code aliases} are extra names matched when counting mentions. */
@Entity
@Table(name = "competitors")
public class Competitor {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "user_id", nullable = false)
	private Long userId;

	@Column(name = "brand_name", nullable = false)
	private String brandName;

	@JdbcTypeCode(SqlTypes.ARRAY)
	@Column(nullable = false, columnDefinition = "text[]")
	private List<String> aliases = new ArrayList<>();

	protected Competitor() {
	}

	public Competitor(Long userId, String brandName, List<String> aliases) {
		this.userId = userId;
		this.brandName = brandName;
		this.aliases = new ArrayList<>(aliases);
	}

	public Long getId() {
		return this.id;
	}

	public Long getUserId() {
		return this.userId;
	}

	public String getBrandName() {
		return this.brandName;
	}

	public List<String> getAliases() {
		return this.aliases;
	}

}
