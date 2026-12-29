package com.luxuryforecast.trend.content;

import java.util.List;

/** Client for one kind of article source. Implementations return raw text; cleaning and storage are shared. */
interface ContentSource {

	/** Whether this client reads the given {@code sources} row. */
	boolean supports(Source source);

	/** False when the source is switched off or has no credentials; it is then skipped. */
	boolean enabled();

	/** @throws ContentSourceException when nothing could be read */
	List<FetchedArticle> fetch(Source source);

}
