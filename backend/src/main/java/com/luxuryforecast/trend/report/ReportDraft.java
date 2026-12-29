package com.luxuryforecast.trend.report;

import java.util.List;

/** Finished Markdown with the sources it cites. */
record ReportDraft(String content, List<Citation> citations) {

}
