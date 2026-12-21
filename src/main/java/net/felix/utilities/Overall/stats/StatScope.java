package net.felix.utilities.Overall.stats;

/**
 * Scope of a statistic entry, kept explicit so a future live/session screen can split
 * session entries from all-time and season totals without changing providers.
 */
public enum StatScope {
	ALL_TIME,
	SEASON,
	SESSION
}
