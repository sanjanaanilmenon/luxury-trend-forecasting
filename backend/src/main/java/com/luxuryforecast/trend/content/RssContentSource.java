package com.luxuryforecast.trend.content;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.util.Date;
import java.util.List;

import com.rometools.rome.feed.synd.SyndContent;
import com.rometools.rome.feed.synd.SyndEntry;
import com.rometools.rome.io.FeedException;
import com.rometools.rome.io.SyndFeedInput;
import com.rometools.rome.io.XmlReader;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

/** RSS and Atom feeds. The XML is untrusted: a DOCTYPE is refused, which also rules out external entities. */
@Component
class RssContentSource implements ContentSource {

	private final ContentProperties props;

	private final RestClient http;

	@Autowired
	RssContentSource(ContentProperties props) {
		this(props, ContentHttp.builder(props, true));
	}

	RssContentSource(ContentProperties props, RestClient.Builder http) {
		this.props = props;
		this.http = ContentHttp.build(http, props);
	}

	@Override
	public boolean supports(Source source) {
		return source.getType() == SourceType.RSS;
	}

	@Override
	public boolean enabled() {
		return this.props.rss().enabled();
	}

	@Override
	public List<FetchedArticle> fetch(Source source) {
		byte[] xml = ContentHttp.read(this.http.get().uri(URI.create(source.getUrl())), this.props);
		SyndFeedInput input = new SyndFeedInput();
		input.setAllowDoctypes(false);
		// The encoding comes from the XML itself: feeds are often served with a wrong or missing charset.
		try (XmlReader reader = new XmlReader(new ByteArrayInputStream(xml), true)) {
			return input.build(reader).getEntries().stream().map(RssContentSource::toArticle).toList();
		}
		catch (FeedException | IOException | IllegalArgumentException ex) {
			throw new ContentSourceException("Not a readable feed: " + ex.getClass().getSimpleName());
		}
	}

	private static FetchedArticle toArticle(SyndEntry entry) {
		Date date = (entry.getPublishedDate() != null) ? entry.getPublishedDate() : entry.getUpdatedDate();
		return new FetchedArticle(entry.getLink(), entry.getTitle(), body(entry),
				(date != null) ? date.toInstant() : null);
	}

	/** Full text when the feed has it, otherwise the excerpt. */
	private static String body(SyndEntry entry) {
		for (SyndContent content : entry.getContents()) {
			if (StringUtils.hasText(content.getValue())) {
				return content.getValue();
			}
		}
		return (entry.getDescription() != null) ? entry.getDescription().getValue() : null;
	}

}
