package com.luxuryforecast.trend.provider;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.stereotype.Component;

/**
 * Parses a Google Trends "interest over time" CSV export.
 * <p>
 * Expected shape (confirm against a real export before relying on it, see requirements section 9.2):
 *
 * <pre>
 * Category: All categories
 *
 * Week,quiet luxury: (United States),fashion: (United States)
 * 2025-11-30,45,80
 * 2025-12-07,&lt;1,78
 * </pre>
 *
 * Rules: lines before the header row (first cell {@code Week} or {@code Time}) are skipped; the {@code ": (Region)"}
 * suffix is removed from term names and returned as {@link ParsedCsv#regionName()}; {@code "<1"} is read as
 * {@value #BELOW_ONE}; rows must be exactly one week apart.
 */
@Component
public class GoogleTrendsCsvParser {

	/** Value used for Google's "&lt;1" (non-zero but below 1). */
	public static final double BELOW_ONE = 0.5;

	private static final Set<String> HEADER_FIRST_CELLS = Set.of("week", "time");

	private static final Pattern REGION_SUFFIX = Pattern.compile("^(.*?):\\s*\\((.+)\\)\\s*$");

	public ParsedCsv parse(String content) {
		String[] lines = content.replace("﻿", "").split("\\R");
		int header = -1;
		for (int i = 0; i < lines.length; i++) {
			List<String> cells = splitCsvLine(lines[i]);
			if (!cells.isEmpty() && HEADER_FIRST_CELLS.contains(cells.get(0).trim().toLowerCase(Locale.ROOT))) {
				header = i;
				break;
			}
		}
		if (header < 0) {
			throw new CsvFormatException("No header row starting with 'Week' or 'Time' found");
		}

		List<String> headerCells = splitCsvLine(lines[header]);
		if (headerCells.size() < 2) {
			throw new CsvFormatException("Header row has no term columns");
		}
		List<String> terms = new ArrayList<>();
		String regionName = null;
		for (String cell : headerCells.subList(1, headerCells.size())) {
			Matcher m = REGION_SUFFIX.matcher(cell.trim());
			if (m.matches()) {
				terms.add(m.group(1).trim());
				regionName = m.group(2).trim();
			}
			else {
				terms.add(cell.trim());
			}
		}

		Map<String, List<WeeklyPoint>> series = new LinkedHashMap<>();
		terms.forEach(t -> series.put(t, new ArrayList<>()));
		LocalDate previous = null;
		for (int i = header + 1; i < lines.length; i++) {
			if (lines[i].isBlank()) {
				continue;
			}
			List<String> cells = splitCsvLine(lines[i]);
			if (cells.size() != terms.size() + 1) {
				throw new CsvFormatException("Line " + (i + 1) + ": expected " + (terms.size() + 1) + " columns");
			}
			LocalDate week = parseDate(cells.get(0), i + 1);
			if (previous != null && !week.equals(previous.plusWeeks(1))) {
				throw new CsvFormatException("Line " + (i + 1) + ": rows are not one week apart (not weekly data?)");
			}
			previous = week;
			for (int c = 0; c < terms.size(); c++) {
				series.get(terms.get(c)).add(new WeeklyPoint(week, parseValue(cells.get(c + 1), i + 1)));
			}
		}
		if (previous == null) {
			throw new CsvFormatException("File has no data rows");
		}
		return new ParsedCsv(terms, series, regionName);
	}

	private static LocalDate parseDate(String cell, int line) {
		String text = cell.trim();
		try {
			return LocalDate.parse(text.length() > 10 ? text.substring(0, 10) : text);
		}
		catch (DateTimeParseException ex) {
			throw new CsvFormatException("Line " + line + ": invalid date '" + text + "'");
		}
	}

	private static double parseValue(String cell, int line) {
		String text = cell.trim();
		if (text.equals("<1")) {
			return BELOW_ONE;
		}
		try {
			return Double.parseDouble(text);
		}
		catch (NumberFormatException ex) {
			throw new CsvFormatException("Line " + line + ": invalid value '" + text + "'");
		}
	}

	/** Minimal CSV splitting with double-quote support. */
	static List<String> splitCsvLine(String line) {
		List<String> cells = new ArrayList<>();
		StringBuilder current = new StringBuilder();
		boolean quoted = false;
		for (int i = 0; i < line.length(); i++) {
			char ch = line.charAt(i);
			if (quoted) {
				if (ch == '"' && i + 1 < line.length() && line.charAt(i + 1) == '"') {
					current.append('"');
					i++;
				}
				else if (ch == '"') {
					quoted = false;
				}
				else {
					current.append(ch);
				}
			}
			else if (ch == '"') {
				quoted = true;
			}
			else if (ch == ',') {
				cells.add(current.toString());
				current.setLength(0);
			}
			else {
				current.append(ch);
			}
		}
		cells.add(current.toString());
		return cells;
	}

	/** @param regionName region name from the header suffix, for example "United States"; null when absent */
	public record ParsedCsv(List<String> terms, Map<String, List<WeeklyPoint>> series, String regionName) {
	}

	public static class CsvFormatException extends IllegalArgumentException {

		public CsvFormatException(String message) {
			super(message);
		}

	}

}
