package com.luxuryforecast.trend.report;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.luxuryforecast.trend.ai.AiException;
import com.luxuryforecast.trend.ai.ChatClient;
import com.luxuryforecast.trend.ai.ChatClient.ChatRequest;
import com.luxuryforecast.trend.trends.TrendService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/** Lets the language model write the report and returns it only if it passes {@link ReportValidator}. */
@Component
class AiReportWriter {

	static final String NOTICE = "Written by AI from search data and the numbered sources. Check the sources before "
			+ "relying on a statement.";

	private static final Logger log = LoggerFactory.getLogger(AiReportWriter.class);

	private final ChatClient chat;

	private final ReportProperties props;

	/** Reports hold no user data, so users asking about the same unchanged data share the generated text. */
	private final Cache<String, ReportDraft> drafts;

	AiReportWriter(ObjectProvider<ChatClient> chat, ReportProperties props) {
		this.chat = chat.getIfAvailable();
		this.props = props;
		this.drafts = Caffeine.newBuilder().maximumSize(50).expireAfterWrite(props.cacheTtl()).build();
	}

	/** Empty when AI is off, there is nothing to cite, the call fails or takes too long, or the text is rejected. */
	Optional<ReportDraft> write(ReportContext full, Duration timeLeft) {
		if (this.chat == null || full.trends().isEmpty()) {
			return Optional.empty();
		}
		ReportContext context = fitToTokenCap(full);
		if (context.sources().isEmpty()) {
			return Optional.empty();
		}
		String input = ReportPrompt.input(context);
		ReportDraft cached = this.drafts.getIfPresent(input);
		if (cached != null) {
			return Optional.of(cached);
		}
		try {
			String text = call(new ChatRequest(ReportPrompt.INSTRUCTIONS, input, this.props.maxOutputTokens()), timeLeft);
			Optional<ReportDraft> draft = ReportValidator.validate(text, context).map(d -> frame(d, context));
			if (draft.isEmpty()) {
				log.warn("Generated report for {} was rejected: too many unsupported statements", context.region());
			}
			draft.ifPresent(d -> this.drafts.put(input, d));
			return draft;
		}
		catch (AiException ex) {
			log.warn("Generating the report for {} failed: {}", context.region(), ex.getMessage());
			return Optional.empty();
		}
		catch (RuntimeException ex) {
			log.error("Generating the report for {} failed", context.region(), ex);
			return Optional.empty();
		}
	}

	private static ReportDraft frame(ReportDraft draft, ReportContext context) {
		return new ReportDraft(PlainReportWriter.title(context) + "*" + NOTICE + "*\n\n" + draft.content() + "\n"
				+ TrendService.SOURCE_LABEL + "\n", draft.citations());
	}

	/** Drops the sources of the lowest-ranked trends until the prompt fits. */
	private ReportContext fitToTokenCap(ReportContext context) {
		int limit = this.props.maxTokens() - this.props.maxOutputTokens() - estimateTokens(ReportPrompt.INSTRUCTIONS);
		ReportContext fitted = context;
		while (!fitted.sources().isEmpty() && estimateTokens(ReportPrompt.input(fitted)) > limit) {
			fitted = fitted.withSources(fitted.sources().size() - 1);
		}
		return fitted;
	}

	/** Rounds up on purpose: English averages about four characters per token, other scripts far fewer. */
	static int estimateTokens(String text) {
		long ascii = text.chars().filter(c -> c < 128).count();
		return (int) (ascii / 3 + (text.length() - ascii) * 2) + 1;
	}

	/** The HTTP read timeout alone does not bound the whole call, so the wait is limited here. */
	private String call(ChatRequest request, Duration timeLeft) {
		FutureTask<String> task = new FutureTask<>(() -> this.chat.complete(request));
		Thread.ofVirtual().name("report-ai").start(task);
		try {
			return task.get(Math.max(0, timeLeft.toMillis()), TimeUnit.MILLISECONDS);
		}
		catch (TimeoutException ex) {
			throw new AiException("no answer within the time budget");
		}
		catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
			throw new AiException("interrupted");
		}
		catch (ExecutionException ex) {
			if (ex.getCause() instanceof AiException ai) {
				throw ai;
			}
			throw new AiException("unexpected " + ex.getCause().getClass().getSimpleName());
		}
		finally {
			task.cancel(true);
		}
	}

}
