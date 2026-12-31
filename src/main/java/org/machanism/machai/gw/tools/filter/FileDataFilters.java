package org.machanism.machai.gw.tools.filter;

import java.util.Collections;
import java.util.Map;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.TreeMap;

public final class FileDataFilters {

	private static final Map<String, FileDataFilter> FILTERS = load();

	private FileDataFilters() {
	}

	private static Map<String, FileDataFilter> load() {
		Map<String, FileDataFilter> filters = new TreeMap<>();
		for (FileDataFilter filter : ServiceLoader.load(FileDataFilter.class,
				FileDataFilter.class.getClassLoader())) {
			if (filters.put(filter.getFilterName(), filter) != null) {
				throw new IllegalStateException("Duplicate filter name: " + filter.getFilterName());
			}
		}
		return Collections.unmodifiableMap(filters);
	}

	public static Set<String> names() {
		return FILTERS.keySet();
	}

	public static FileDataFilter get(String name) {
		FileDataFilter filter = FILTERS.get(name);
		if (filter == null) {
			throw new IllegalArgumentException(
					"Unknown filter: '" + name + "'. Supported filters: " + names());
		}
		return filter;
	}

	public static String apply(String filterNames, String text) {
		String result = text;
		for (String name : filterNames.split(",")) {
			if (!name.trim().isEmpty()) {
				result = get(name.trim()).filter(result);
			}
		}
		return result;
	}
}