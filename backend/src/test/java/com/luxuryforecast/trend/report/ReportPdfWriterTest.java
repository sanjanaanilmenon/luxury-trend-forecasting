package com.luxuryforecast.trend.report;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.openpdf.text.pdf.PdfArray;
import org.openpdf.text.pdf.PdfDictionary;
import org.openpdf.text.pdf.PdfName;
import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;

import static org.assertj.core.api.Assertions.assertThat;

class ReportPdfWriterTest {

	private final ReportPdfWriter writer = new ReportPdfWriter();

	@Test
	void rendersMarkdownWithoutItsSyntaxAndLinksCitations() throws IOException {
		byte[] pdf = write("""
				# Trend report: US

				## Summary
				- **Quiet luxury** leads. [1]
				  - nested *point*

				1. first
				2. second

				> quoted

				Escaped \\[title\\].
				""", List.of(new Citation(1, 7L, "A title", "https://news.example/a")));
		assertThat(new String(pdf, 0, 5, StandardCharsets.US_ASCII)).isEqualTo("%PDF-");
		PdfReader reader = new PdfReader(pdf);
		assertThat(text(reader)).contains("Trend report: US", "Summary", "Quiet luxury", "leads. [1]", "nested",
				"first", "second", "quoted", "Escaped [title].", "Sources", "[1] A title", "https://news.example/a")
			.doesNotContain("**", "##", "\\[");
		assertThat(links(reader)).contains("https://news.example/a");
	}

	@Test
	void handlesCharactersOutsideLatin1() throws IOException {
		byte[] pdf = write("Łódź, Čapek, Ελλάδα, Москва – “été” € 東京 \uD83D\uDC5C end \uD83D",
				List.of(new Citation(1, 1L, "Tendències ő 日本", "https://news.example/ő")));
		assertThat(text(new PdfReader(pdf))).contains("Łódź", "Čapek", "Ελλάδα", "Москва", "été", "€", "??", "end");
	}

	@Test
	void ignoresUnsafeLinksAndEmptyContent() throws IOException {
		PdfReader reader = new PdfReader(
				write("[x](javascript:alert(1))", List.of(new Citation(1, 1L, "t", "javascript:alert(1)"))));
		assertThat(links(reader)).isEmpty();
		assertThat(new PdfReader(write("", List.of())).getNumberOfPages()).isEqualTo(1);
		assertThat(new PdfReader(write("A line of text.\n\n".repeat(200), List.of())).getNumberOfPages())
			.isGreaterThan(1);
	}

	private byte[] write(String content, List<Citation> citations) {
		Report report = new Report(1L, "US");
		report.complete(content, citations);
		return this.writer.write(report);
	}

	private static String text(PdfReader reader) throws IOException {
		var extractor = new PdfTextExtractor(reader);
		StringBuilder sb = new StringBuilder();
		for (int page = 1; page <= reader.getNumberOfPages(); page++) {
			sb.append(extractor.getTextFromPage(page)).append('\n');
		}
		return sb.toString();
	}

	private static List<String> links(PdfReader reader) {
		PdfArray annotations = reader.getPageN(1).getAsArray(PdfName.ANNOTS);
		if (annotations == null) {
			return List.of();
		}
		return annotations.getElements()
			.stream()
			.map(o -> (PdfDictionary) PdfReader.getPdfObject(o))
			.map(a -> a.getAsDict(PdfName.A).getAsString(PdfName.URI).toString())
			.toList();
	}

}
