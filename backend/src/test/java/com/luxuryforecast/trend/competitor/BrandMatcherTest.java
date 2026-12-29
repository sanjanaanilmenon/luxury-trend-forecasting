package com.luxuryforecast.trend.competitor;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.assertj.core.api.Assertions.assertThat;

class BrandMatcherTest {

	@ParameterizedTest
	@CsvSource(delimiter = '|', quoteCharacter = '"', textBlock = """
			Gucci          | GUCCI's new bag             | true
			Gucci          | a Gucci-clad crowd          | true
			Gucci          | the Guccification of style  | false
			Coach          | stagecoach                  | false
			Herm\u00E8s    | HERM\u00C8S opens a store   | true
			Herm\u00E8s    | Herme\u0300s opens a store  | true
			Herm\u00E8s    | Hermes parcels              | false
			Chlo           | Chlo\u00E9 show             | false
			\u041F\u0440\u0430\u0434\u0430 | \u043F\u0440\u0430\u0434\u0430 now | true
			Miu Miu        | the miu   miu look          | true
			Tod's          | Tod\u2019s loafers          | true
			A.P.C.         | jeans by A.P.C., again      | true
			A.P.C.         | AXPXCX                      | false
			H&M            | H&M sale                    | true
			""")
	void matchesWholeWordsOnly(String name, String text, boolean expected) {
		assertThat(new BrandMatcher(List.of(name)).matches(text)).isEqualTo(expected);
	}

	@Test
	void matchesAliases() {
		Competitor competitor = new Competitor(1L, "Louis Vuitton", List.of("LV", "louis  vuitton"));
		assertThat(BrandMatcher.names(competitor)).containsExactly("louis vuitton", "lv");
		BrandMatcher matcher = new BrandMatcher(BrandMatcher.names(competitor));
		assertThat(matcher.matches("New LV trunk")).isTrue();
		assertThat(matcher.matches("Louis Philippe")).isFalse();
		assertThat(matcher.matches(null)).isFalse();
	}

}
