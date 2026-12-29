package com.luxuryforecast.trend.report;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

import org.commonmark.node.BlockQuote;
import org.commonmark.node.BulletList;
import org.commonmark.node.Code;
import org.commonmark.node.Emphasis;
import org.commonmark.node.FencedCodeBlock;
import org.commonmark.node.HardLineBreak;
import org.commonmark.node.Heading;
import org.commonmark.node.Image;
import org.commonmark.node.IndentedCodeBlock;
import org.commonmark.node.Link;
import org.commonmark.node.Node;
import org.commonmark.node.OrderedList;
import org.commonmark.node.SoftLineBreak;
import org.commonmark.node.StrongEmphasis;
import org.commonmark.node.Text;
import org.openpdf.text.Chunk;
import org.openpdf.text.Document;
import org.openpdf.text.Font;
import org.openpdf.text.ListItem;
import org.openpdf.text.PageSize;
import org.openpdf.text.Paragraph;
import org.openpdf.text.Phrase;
import org.openpdf.text.pdf.BaseFont;
import org.openpdf.text.pdf.PdfWriter;

import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/** Renders a finished report's Markdown and its citations as a PDF. */
@Component
class ReportPdfWriter {

	private static final float BODY_SIZE = 10.5f;

	private static final float LEADING = 1.45f;

	private static final float LIST_INDENT = 14;

	private final BaseFont regular = load("LiberationSans-Regular");

	private final BaseFont bold = load("LiberationSans-Bold");

	private final BaseFont italic = load("LiberationSans-Italic");

	private final BaseFont boldItalic = load("LiberationSans-BoldItalic");

	/** Embedded Unicode fonts: the standard PDF fonts cannot show characters outside Latin-1. */
	private static BaseFont load(String name) {
		try {
			byte[] ttf = new ClassPathResource("liberation/" + name + ".ttf").getContentAsByteArray();
			return BaseFont.createFont(name + ".ttf", BaseFont.IDENTITY_H, BaseFont.EMBEDDED, true, ttf, null);
		}
		catch (IOException ex) {
			throw new UncheckedIOException("Cannot load the font " + name, ex);
		}
	}

	byte[] write(Report report) {
		var out = new ByteArrayOutputStream();
		Document document = new Document(PageSize.A4, 56, 56, 56, 56);
		PdfWriter.getInstance(document, out);
		document.addTitle("Trend report " + report.getRegion());
		document.open();
		Node root = Markdown.parse((report.getContent() == null) ? "" : report.getContent());
		boolean written = false;
		for (Node block = root.getFirstChild(); block != null; block = block.getNext()) {
			addBlock(document, block, 0);
			written = true;
		}
		List<Citation> citations = (report.getCitations() == null) ? List.of() : report.getCitations();
		if (!citations.isEmpty()) {
			document.add(heading(2, phrase("Sources", new Style(headingSize(2), true, false))));
			citations.forEach(c -> document.add(citation(c)));
		}
		else if (!written) {
			document.add(new Paragraph(" ")); // a PDF needs at least one page
		}
		document.close();
		return out.toByteArray();
	}

	private void addBlock(Document document, Node block, float indent) {
		Style body = new Style(BODY_SIZE, false, false);
		switch (block) {
			case Heading h -> document.add(heading(h.getLevel(),
					inline(h, new Style(headingSize(h.getLevel()), true, false))));
			case BulletList list -> document.add(list(list, false, indent));
			case OrderedList list -> document.add(list(list, true, indent));
			case BlockQuote quote -> {
				for (Node child = quote.getFirstChild(); child != null; child = child.getNext()) {
					addBlock(document, child, indent + LIST_INDENT);
				}
			}
			case FencedCodeBlock code -> document.add(paragraph(phrase(code.getLiteral(), body), indent));
			case IndentedCodeBlock code -> document.add(paragraph(phrase(code.getLiteral(), body), indent));
			case org.commonmark.node.Paragraph p -> document.add(paragraph(inline(p, body), indent));
			default -> {
				// Rules and raw HTML have no text to show.
			}
		}
	}

	private org.openpdf.text.List list(Node list, boolean ordered, float indent) {
		var result = new org.openpdf.text.List(ordered, LIST_INDENT);
		result.setIndentationLeft(indent);
		result.setListSymbol(new Chunk("\u2022", font(new Style(BODY_SIZE, false, false))));
		if (list instanceof OrderedList numbered && numbered.getMarkerStartNumber() != null) {
			result.setFirst(numbered.getMarkerStartNumber());
		}
		for (Node item = list.getFirstChild(); item != null; item = item.getNext()) {
			Phrase text = new Phrase();
			for (Node child = item.getFirstChild(); child != null; child = child.getNext()) {
				if (!(child instanceof BulletList) && !(child instanceof OrderedList)) {
					text.addAll(inline(child, new Style(BODY_SIZE, false, false)).getChunks());
				}
			}
			ListItem listItem = new ListItem(BODY_SIZE * LEADING, "", font(new Style(BODY_SIZE, false, false)));
			listItem.addAll(text.getChunks());
			listItem.setSpacingAfter(3);
			result.add(listItem);
			for (Node child = item.getFirstChild(); child != null; child = child.getNext()) {
				if (child instanceof BulletList || child instanceof OrderedList) {
					result.add(list(child, child instanceof OrderedList, LIST_INDENT));
				}
			}
		}
		return result;
	}

	private Paragraph citation(Citation citation) {
		Style style = new Style(BODY_SIZE - 1, false, false);
		Phrase text = phrase("[" + citation.index() + "] ", style);
		for (String part : List.of(citation.title() + "\n", citation.url())) {
			for (Chunk chunk : chunks(part, style)) {
				text.add(link(chunk, citation.url()));
			}
		}
		return paragraph(text, 0);
	}

	private static Paragraph heading(int level, Phrase text) {
		Paragraph paragraph = new Paragraph(headingSize(level) * LEADING);
		paragraph.addAll(text.getChunks());
		paragraph.setSpacingBefore((level == 1) ? 0 : 10);
		paragraph.setSpacingAfter(4);
		return paragraph;
	}

	private static Paragraph paragraph(Phrase text, float indent) {
		Paragraph paragraph = new Paragraph(BODY_SIZE * LEADING);
		paragraph.addAll(text.getChunks());
		paragraph.setIndentationLeft(indent);
		paragraph.setSpacingAfter(6);
		return paragraph;
	}

	private static float headingSize(int level) {
		return switch (level) {
			case 1 -> 20;
			case 2 -> 15;
			case 3 -> 12.5f;
			default -> BODY_SIZE;
		};
	}

	private Phrase inline(Node parent, Style style) {
		Phrase phrase = new Phrase();
		appendInline(phrase, parent, style, null);
		return phrase;
	}

	private void appendInline(Phrase phrase, Node parent, Style style, String url) {
		for (Node node = parent.getFirstChild(); node != null; node = node.getNext()) {
			switch (node) {
				case Text text -> append(phrase, text.getLiteral(), style, url);
				case Code code -> append(phrase, code.getLiteral(), style, url);
				case SoftLineBreak line -> append(phrase, " ", style, url);
				case HardLineBreak line -> append(phrase, "\n", style, url);
				case StrongEmphasis strong -> appendInline(phrase, strong, style.withBold(), url);
				case Emphasis emphasis -> appendInline(phrase, emphasis, style.withItalic(), url);
				case Link link -> appendInline(phrase, link, style, link.getDestination());
				case Image image -> appendInline(phrase, image, style, url); // the alt text
				default -> appendInline(phrase, node, style, url);
			}
		}
	}

	private void append(Phrase phrase, String text, Style style, String url) {
		chunks(text, style).forEach(chunk -> phrase.add((url == null) ? chunk : link(chunk, url)));
	}

	private Phrase phrase(String text, Style style) {
		Phrase phrase = new Phrase();
		append(phrase, text, style, null);
		return phrase;
	}

	private List<Chunk> chunks(String text, Style style) {
		String shown = printable(text, baseFont(style));
		return shown.isEmpty() ? List.of() : List.of(new Chunk(shown, font(style)));
	}

	private static Chunk link(Chunk chunk, String url) {
		if (url.matches("(?i)https?://.+")) {
			chunk.setAnchor(url);
			chunk.setUnderline(0.4f, -1.5f);
		}
		return chunk;
	}

	/** Characters the font has no glyph for (for example Chinese or emoji) become a question mark. */
	static String printable(String text, BaseFont font) {
		StringBuilder sb = new StringBuilder(text.length());
		text.codePoints().forEach(cp -> {
			if (cp == '\n') {
				sb.append('\n');
			}
			else if (cp == '\t') {
				sb.append(' ');
			}
			else if (Character.isISOControl(cp) || Character.getType(cp) == Character.FORMAT) {
				return;
			}
			else {
				sb.appendCodePoint(font.charExists(cp) ? cp : '?');
			}
		});
		return sb.toString();
	}

	private Font font(Style style) {
		return new Font(baseFont(style), style.size());
	}

	private BaseFont baseFont(Style style) {
		if (style.bold()) {
			return style.italic() ? this.boldItalic : this.bold;
		}
		return style.italic() ? this.italic : this.regular;
	}

	private record Style(float size, boolean bold, boolean italic) {

		Style withBold() {
			return new Style(this.size, true, this.italic);
		}

		Style withItalic() {
			return new Style(this.size, this.bold, true);
		}

	}

}
