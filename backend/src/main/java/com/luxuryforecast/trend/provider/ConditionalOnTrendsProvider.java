package com.luxuryforecast.trend.provider;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.context.annotation.Condition;
import org.springframework.context.annotation.ConditionContext;
import org.springframework.context.annotation.Conditional;
import org.springframework.core.env.Environment;
import org.springframework.core.type.AnnotatedTypeMetadata;

/**
 * Creates a provider only when it is the primary or the fallback, so an unused one needs no credentials and a selected
 * one fails at startup without them.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Conditional(ConditionalOnTrendsProvider.Selected.class)
@interface ConditionalOnTrendsProvider {

	/** The provider's {@link TrendsProvider#name()}. */
	String value();

	class Selected implements Condition {

		@Override
		public boolean matches(ConditionContext context, AnnotatedTypeMetadata metadata) {
			Object name = metadata.getAnnotationAttributes(ConditionalOnTrendsProvider.class.getName()).get("value");
			Environment env = context.getEnvironment();
			return name.equals(env.getProperty("app.trends.provider"))
					|| name.equals(env.getProperty("app.trends.fallback-provider"));
		}

	}

}
