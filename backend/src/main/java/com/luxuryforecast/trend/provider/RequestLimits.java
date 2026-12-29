package com.luxuryforecast.trend.provider;

/**
 * Request quota of a metered provider.
 *
 * @param monthly requests allowed per calendar month
 * @param onDemandMonthly monthly total at which on-demand pulls stop, keeping the rest for the weekly run
 * @param hourly requests allowed in any hour; further requests wait
 */
public record RequestLimits(int monthly, int onDemandMonthly, int hourly) {

}
