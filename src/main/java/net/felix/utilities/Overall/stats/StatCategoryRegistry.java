package net.felix.utilities.Overall.stats;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Registry for {@link StatCategory} providers. Each provider builds one category independently;
 * if a provider fails, an isolated error card is returned instead of breaking the screen.
 */
public final class StatCategoryRegistry {

	private static final Logger LOGGER = LoggerFactory.getLogger("cclive-utilities/stats");
	private static final StatCategoryRegistry DEFAULT_INSTANCE = createDefaultRegistry();

	private record Registration(String id, String title, StatIcon icon, Supplier<StatCategory> provider) {
	}

	private final Map<String, Registration> registrations = new LinkedHashMap<>();

	public StatCategoryRegistry() {
	}

	public static StatCategoryRegistry defaults() {
		return DEFAULT_INSTANCE;
	}

	private static StatCategoryRegistry createDefaultRegistry() {
		StatCategoryRegistry registry = new StatCategoryRegistry();
		StatProviders.registerAll(registry);
		return registry;
	}

	/** Registers a category provider; a duplicate {@code id} replaces the earlier registration. */
	public synchronized void register(String id, String title, StatIcon icon, Supplier<StatCategory> provider) {
		if (id == null || id.isBlank()) {
			throw new IllegalArgumentException("Stat category id must not be blank");
		}
		Objects.requireNonNull(provider, "provider");
		String safeTitle = title == null || title.isBlank() ? id : title;
		StatIcon safeIcon = icon == null ? StatIcon.OVERVIEW : icon;
		registrations.put(id, new Registration(id, safeTitle, safeIcon, provider));
	}

	public synchronized int size() {
		return registrations.size();
	}

	/** Evaluates all registered providers in order, isolating any failing provider as an error card. */
	public List<StatCategory> buildAll() {
		List<Registration> snapshot;
		synchronized (this) {
			snapshot = new ArrayList<>(registrations.values());
		}
		List<StatCategory> categories = new ArrayList<>(snapshot.size());
		for (Registration reg : snapshot) {
			try {
				StatCategory category = reg.provider().get();
				if (category == null) {
					throw new IllegalStateException("Stat provider returned null");
				}
				categories.add(category);
			} catch (Throwable t) {
				LOGGER.error("Failed to build stat category '{}'", reg.id(), t);
				categories.add(errorCategory(reg, t));
			}
		}
		return categories;
	}

	private static StatCategory errorCategory(Registration reg, Throwable error) {
		String message = error.getMessage();
		String detail = error.getClass().getSimpleName()
				+ (message != null && !message.isBlank() ? ": " + message : "");
		StatEntry errorEntry = StatEntry.error("Statistiken konnten nicht geladen werden", detail);
		return new StatCategory(
				reg.id(),
				reg.title(),
				reg.icon(),
				List.of(new StatCategory.Section("Fehler", List.of(errorEntry))));
	}
}
