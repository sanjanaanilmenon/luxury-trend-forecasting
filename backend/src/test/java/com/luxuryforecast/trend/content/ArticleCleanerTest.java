package com.luxuryforecast.trend.content;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class ArticleCleanerTest {

	@Test
	void turnsHtmlIntoPlainText() {
		String html = "<p>Miu&#160;Miu &amp; <b>Prada</b></p><script>alert(1)</script>\n<p>He\u00ADr\u200Bm\u0000e\u0300s</p>";
		assertThat(ArticleCleaner.text(html, 100)).isEqualTo("Miu Miu & Prada Herm\u00E8s");
		assertThat(ArticleCleaner.text(null, 100)).isEmpty();
	}

	@Test
	void boundsTheLengthWithoutSplittingACharacter() {
		assertThat(ArticleCleaner.text("abcdef", 3)).isEqualTo("abc");
		assertThat(ArticleCleaner.text("ab\uD83D\uDC5C", 3)).isEqualTo("ab");
	}

	@Test
	void normalizesUrls() {
		assertThat(ArticleCleaner.url(" HTTPS://WWW.Example.com:443/Bags/?id=7&utm_source=rss&fbclid=x#top "))
			.contains("https://www.example.com/Bags/?id=7");
		assertThat(ArticleCleaner.url("https://example.com?utm_medium=feed")).contains("https://example.com/");
		assertThat(ArticleCleaner.url("https://example.com/a%2Fb?q=a%26b")).contains("https://example.com/a%2Fb?q=a%26b");
	}

	@ParameterizedTest
	@ValueSource(strings = { "javascript:alert(1)", "ftp://example.com/a", "/relative", "https:///nohost", "not a url",
			"https://user:pw@example.com/", "" })
	void rejectsOtherUrls(String url) {
		assertThat(ArticleCleaner.url(url)).isEmpty();
	}

	@Test
	void rejectsUrlsTooLongToStore() {
		assertThat(ArticleCleaner.url("https://example.com/" + "a".repeat(2048))).isEmpty();
	}

	@Test
	void titleHashIgnoresCaseAndPunctuation() {
		assertThat(ArticleCleaner.titleHash("Gucci\u2019s new bag!")).isEqualTo(ArticleCleaner.titleHash("GUCCI'S  New Bag"));
		assertThat(ArticleCleaner.titleHash("Gucci bag")).isNotEqualTo(ArticleCleaner.titleHash("Prada bag"));
		assertThat(ArticleCleaner.titleHash("?!")).isNotEqualTo(ArticleCleaner.titleHash("..."));
	}

}
