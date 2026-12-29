package com.luxuryforecast.trend.report;

import java.util.List;

import org.commonmark.node.AbstractVisitor;
import org.commonmark.node.HtmlBlock;
import org.commonmark.node.HtmlInline;
import org.commonmark.node.Image;
import org.commonmark.node.Link;
import org.commonmark.node.LinkReferenceDefinition;
import org.commonmark.node.Node;
import org.commonmark.parser.Parser;

/** Markdown helpers. Report content is rendered in the browser and in the PDF export. */
final class Markdown {

	private static final Parser PARSER = Parser.builder().build();

	private Markdown() {
	}

	static Node parse(String markdown) {
		return PARSER.parse(markdown);
	}

	/** Makes text from an article or a term show as written, on one line. */
	static String escape(String text) {
		return text.replaceAll("\\s+", " ").trim().replaceAll("([\\\\`*_{}\\[\\]<>#!|~&])", "\\\\$1");
	}

	/** Whether the text contains links, images or HTML, which generated reports must not. */
	static boolean hasActiveContent(String markdown) {
		boolean[] found = new boolean[1];
		parse(markdown).accept(new AbstractVisitor() {

			@Override
			public void visit(Link link) {
				found[0] = true;
			}

			@Override
			public void visit(Image image) {
				found[0] = true;
			}

			@Override
			public void visit(HtmlInline html) {
				found[0] = true;
			}

			@Override
			public void visit(HtmlBlock html) {
				found[0] = true;
			}

			@Override
			public void visit(LinkReferenceDefinition definition) {
				found[0] = true;
			}

		});
		return found[0];
	}

	static List<String> lines(String markdown) {
		return markdown.replace("\r\n", "\n").replace('\r', '\n').lines().toList();
	}

}
