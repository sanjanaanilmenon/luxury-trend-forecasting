package com.luxuryforecast.trend.ingest;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.IntPredicate;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import org.springframework.web.util.UriComponentsBuilder;

/** Local stand-in for SerpApi: answers every term with a flat weekly series of 40. */
public class SerpApiStub {

	public final AtomicInteger calls = new AtomicInteger();

	public volatile IntPredicate failCall = call -> false;

	/** Answers wait for this latch, to observe a pull while it runs. */
	public volatile CountDownLatch gate = new CountDownLatch(0);

	/** Answers "no results", as Google does for terms nobody searches for. */
	public volatile boolean empty;

	/** Answers "no results" to the calls it accepts. */
	public volatile IntPredicate emptyCall = call -> false;

	private final HttpServer server;

	public SerpApiStub() {
		try {
			this.server = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
		}
		catch (IOException ex) {
			throw new IllegalStateException(ex);
		}
		this.server.createContext("/search.json", this::respond);
		this.server.start();
	}

	public String url() {
		return "http://127.0.0.1:" + this.server.getAddress().getPort();
	}

	public void reset() {
		this.calls.set(0);
		this.failCall = call -> false;
		this.gate = new CountDownLatch(0);
		this.empty = false;
		this.emptyCall = call -> false;
	}

	public void stop() {
		this.server.stop(0);
	}

	private void respond(HttpExchange exchange) throws IOException {
		int call = this.calls.incrementAndGet();
		boolean fail = this.failCall.test(call);
		try {
			this.gate.await(20, TimeUnit.SECONDS);
		}
		catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
		}
		byte[] body = (this.empty || this.emptyCall.test(call) ? "{\"error\":\"Google Trends hasn't returned any results for this query.\"}"
				: timeline(exchange))
			.getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().add("Content-Type", "application/json");
		exchange.sendResponseHeaders(fail ? 500 : 200, body.length);
		try (exchange) {
			exchange.getResponseBody().write(body);
		}
	}

	private static String timeline(HttpExchange exchange) {
		var params = UriComponentsBuilder.fromUriString("?" + exchange.getRequestURI().getQuery()).build().getQueryParams();
		String[] terms = params.getFirst("q").split(",");
		String[] dates = params.getFirst("date").split(" ");
		List<String> entries = new ArrayList<>();
		for (LocalDate week = LocalDate.parse(dates[0]); !week.isAfter(LocalDate.parse(dates[1])); week = week.plusWeeks(1)) {
			List<String> values = new ArrayList<>();
			for (String term : terms) {
				values.add("{\"query\":\"" + term + "\",\"value\":\"40\",\"extracted_value\":40}");
			}
			entries.add("{\"timestamp\":\"" + week.atStartOfDay().toEpochSecond(ZoneOffset.UTC) + "\",\"values\":["
					+ String.join(",", values) + "]}");
		}
		return "{\"interest_over_time\":{\"timeline_data\":[" + String.join(",", entries) + "]}}";
	}

}
