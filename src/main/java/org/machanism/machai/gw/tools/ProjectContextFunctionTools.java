package org.machanism.machai.gw.tools;

import java.io.File;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.machanism.machai.gw.processor.GuidanceProcessor;
import org.machanism.machai.process.tools.FunctionTools;
import org.machanism.machai.process.tools.Param;
import org.machanism.machai.process.tools.SupportedFor;
import org.machanism.machai.process.tools.Tool;
import org.machanism.machai.projectlayout.ProjectLayout;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

/*@guidance: >>> ${guidances}/def-class-javadoc.md */
/**
 * Provides function tools for managing project-specific context variables.
 * <p>
 * This class registers tools for setting, retrieving, pushing, and popping
 * variables in a project context, enabling stateful data sharing across acts
 * and episodes.
 * </p>
 * <p>
 * Context registries are thread-safe, and compound operations on each project
 * context are synchronized on that context's map. Values returned by the lookup
 * methods are not defensive copies; callers that receive a mutable list are
 * responsible for coordinating any subsequent modifications to it.
 * </p>
 *
 * @author Viktor Tovstyi
 */
@SupportedFor(excludes = GuidanceProcessor.class)
public class ProjectContextFunctionTools implements FunctionTools {

	/**
	 * Sentinel project directory used to store context shared across all projects.
	 */
	private static final File GLOBAL_CONTEXTE = new File("__global__");

	/**
	 * Error text used when a project directory is required but was not supplied.
	 */
	private static final String PROJECT_DIR_MUST_BE_CONFIGURED_MSG = "projectDir must be configured when 'global' is false";

	/**
	 * Thread-safe registry that associates each project directory with its mutable
	 * context-variable map. Values stored by {@link #put(File, String, Object)} are
	 * represented as strings, while values managed by the push and pop operations
	 * may temporarily be lists. Individual maps are also used as synchronization
	 * locks for compound operations on their values.
	 */
	private static final Map<File, Map<String, Object>> contextProjectMap = new ConcurrentHashMap<>();

	/**
	 * Thread-safe registry that associates normalized project directories with
	 * their project layouts.
	 */
	private static final Map<File, ProjectLayout> projectLayoutMap = new ConcurrentHashMap<>();

	/**
	 * Prefix shared by status messages that identify a context variable.
	 */
	private static final String CONTEXT_VARIABLE_PREFIX = "Context variable '";

	/**
	 * Sets or updates a project context variable to save and share data between
	 * acts.
	 * <p>
	 * This method stores or updates a named variable in a special project-specific
	 * data holder associated with a particular project directory. It is used to
	 * share state between different steps, episodes, or acts in a workflow.
	 * <strong>Note:</strong> This is for workflow state sharing only and cannot be
	 * used to set environment variables.
	 * </p>
	 *
	 * @param name       The name of the context variable to set or update.
	 * @param value      The value to assign to the context variable.
	 * @param global     Whether to store the value in the application-wide context
	 *                   shared across projects.
	 * @param projectDir The project directory with which the context variable is
	 *                   associated; ignored when {@code global} is {@code true}.
	 * @throws JsonProcessingException If the value cannot be serialized to JSON.
	 * @throws NullPointerException If {@code global} is {@code false} and
	 *                              {@code projectDir} or {@code name} is
	 *                              {@code null}.
	 */
	@Tool(name = "put_project_context_variable", description = "Sets or updates a project context variable used exclusively to save and share data between acts and workflow steps. Cannot be used to set environment variables.")
	public static void putProjectContextVariable(
			@Param(name = "name", description = "The name of the context variable.") String name,
			@Param(name = "value", description = "The value to assign to the context variable.") String value,
			@Param(name = "global", description = "If true, the value is put to the application context "
					+ "(shared across all projects) instead of the project-specific context.", defaultValue = "false") boolean global,
			File projectDir) throws JsonProcessingException {
		if (global) {
			projectDir = GLOBAL_CONTEXTE;
		}

		put(projectDir, name, value);
	}

	/**
	 * Sets or updates a variable in the context map for the specified project
	 * directory.
	 * <p>
	 * If the value is a {@link String}, it is stored as-is. Otherwise, the value is
	 * serialized to a JSON string using Jackson's {@link ObjectMapper} before being
	 * stored. The variable is associated with the given {@code name} and made
	 * available in the context for the specified {@code projectDir}.
	 * </p>
	 * <p>
	 * This method ensures thread safety by synchronizing the mutation block on the
	 * target project's context map instance.
	 * </p>
	 *
	 * @param projectDir The project directory with which the context variable is
	 *                   associated.
	 * @param name       The name of the context variable to set or update.
	 * @param value      The value to assign to the context variable; if not a
	 *                   string, it will be serialized to JSON.
	 * @throws com.fasterxml.jackson.core.JsonProcessingException If the value
	 *                                                            cannot be
	 *                                                            serialized to
	 *                                                            JSON.
	 * @throws NullPointerException If {@code projectDir} or {@code name} is
	 *                              {@code null}.
	 */
	public static void put(File projectDir, String name, Object value) throws JsonProcessingException {
		Map<String, Object> context = contextProjectMap.computeIfAbsent(
				projectDir, key -> new ConcurrentHashMap<>());

		String result;
		if (value instanceof String) {
			result = (String) value;
		} else {
			result = new ObjectMapper().writeValueAsString(value);
		}

		synchronized (context) {
			context.put(name, result);
		}
	}

	/**
	 * Retrieves the value of a variable from the project-specific context.
	 * <p>
	 * This method accesses a named variable associated with a particular project
	 * directory, making it available for act execution or prompt templates. If the
	 * context does not exist, an {@link IllegalArgumentException} is thrown; an
	 * absent variable is represented by a {@code null} value in the returned map.
	 * As an AI functional tool, it exposes project-context lookup to an AI
	 * workflow.
	 * </p>
	 * <p>
	 * This method synchronizes on the target project's context map while reading
	 * the requested values. If a value is a mutable list, the returned map contains
	 * the original list reference rather than a defensive copy; callers must
	 * coordinate any later modifications to that list.
	 * </p>
	 *
	 * @param projectDir The project directory with which the context variable is
	 *                   associated. May be {@code null} only if {@code global} is
	 *                   {@code true}.
	 * @param names      The names of the context variables to retrieve.
	 * @param global     Whether to retrieve values from the application-wide
	 *                   context shared across projects.
	 * @return A map containing an entry for every requested name. Entries whose
	 *         variables are absent have a {@code null} value. Mutable values, such
	 *         as lists, are returned by reference and are not copied.
	 * @throws IllegalArgumentException If {@code global} is {@code false} and
	 *                                  {@code projectDir} is not configured
	 *                                  ({@code null}), or if no context has been
	 *                                  created for {@code projectDir}.
	 * @throws NullPointerException If {@code names} is {@code null} or contains a
	 *                              {@code null} name.
	 */
	@Tool(name = "get_project_context_variables", description = "Retrieves the value of a variable from the project-specific context. Use this to access a named "
			+ "variable associated with a particular project for act execution or prompt templates.")
	public static Map<String, Object> getProjectContextVariables(
			@Param(name = "names", description = "The names of the context variable to retrieve.") List<String> names,
			@Param(name = "global", description = "If true, the value is saved to the application context "
					+ "(shared across all projects) instead of the project-specific context.", defaultValue = "false") boolean global,
			File projectDir) {

		Map<String, Object> result = new HashMap<>();

		if (global) {
			projectDir = GLOBAL_CONTEXTE;
		}

		if (projectDir == null) {
			throw new IllegalArgumentException(PROJECT_DIR_MUST_BE_CONFIGURED_MSG);
		}

		Map<String, Object> context = contextProjectMap.get(projectDir);
		if (context == null) {
			throw new IllegalArgumentException("No context found for project: " + projectDir);
		}

		synchronized (context) {
			for (String name : names) {
				Object valueObj = context.get(name);
				result.put(name, valueObj);
			}
		}

		return result;
	}

	/**
	 * Pushes a value to a project context variable.
	 * <p>
	 * If the variable does not exist, a new list is created and the value is added.
	 * If the variable exists and is a string, it is converted to a list containing
	 * the original string and the new value. If the variable exists and is already
	 * a list, the new value is appended to the list. If the variable exists and is
	 * of any other type, an error message is returned. As an AI functional tool, it
	 * exposes stack-like context updates to an AI workflow.
	 * </p>
	 * <p>
	 * This operation is atomic and synchronized on the target project's context
	 * map.
	 * </p>
	 *
	 * @param name       The name of the context variable.
	 * @param value      The value to push to the context variable.
	 * @param global     Whether to push to the application-wide context shared
	 *                   across projects.
	 * @param projectDir The project directory with which the context variable is
	 *                   associated; ignored when {@code global} is {@code true}.
	 * @return A success message, or an error message if the operation fails or the
	 *         existing variable has an unsupported type.
	 */
	@Tool(name = "push_project_context_variable", description = "Pushes a value to a project context variable. If the variable exists and is a string, it is converted to a list. Otherwise, the value is appended.")
	public static Object pushProjectContextVariable(
			@Param(name = "name", description = "The name of the context variable.") String name,
			@Param(name = "value", description = "The value to push to the context variable.") String value,
			@Param(name = "global", description = "If true, the value is push to the application context "
					+ "(shared across all projects) instead of the project-specific context.", defaultValue = "false") boolean global,
			File projectDir) {
		if (global) {
			projectDir = GLOBAL_CONTEXTE;
		}

		try {
			Map<String, Object> context = contextProjectMap.computeIfAbsent(
					projectDir, key -> new ConcurrentHashMap<>());

			synchronized (context) {
				Object existing = context.get(name);

				if (existing == null) {
					List<Object> list = new java.util.ArrayList<>();
					list.add(value);
					context.put(name, list);
				} else if (existing instanceof String) {
					List<Object> list = new java.util.ArrayList<>();
					list.add(existing);
					list.add(value);
					context.put(name, list);
				} else if (existing instanceof List) {
					@SuppressWarnings("unchecked")
					List<Object> list = (List<Object>) existing;
					list.add(value);
				} else {
					return "Unsupported variable type for '" + name + "': " + existing.getClass();
				}
			}

			return "Pushed value '" + value + "' to context variable '" + name + "' for project: " + projectDir;
		} catch (Exception e) {
			return "Failed to push context variable: " + e.getMessage();
		}
	}

	/**
	 * Removes and returns a value from a project context variable.
	 * <p>
	 * If the variable is a string, it is removed from the context and returned. If
	 * the variable is a list, a value is removed and returned according to the
	 * specified mode:
	 * </p>
	 * <ul>
	 * <li><b>LIFO</b> (last-in, first-out, default): removes and returns the last
	 * element in the list.</li>
	 * <li><b>FIFO</b> (first-in, first-out): removes and returns the first element
	 * in the list.</li>
	 * </ul>
	 * <p>
	 * If the list becomes empty after removal, the variable is removed from the
	 * context. If the list is reduced to a single element, it is replaced by its
	 * remaining value for simplicity. If the variable does not exist or is of an
	 * unsupported type, an appropriate message is returned. As an AI functional
	 * tool, it exposes context-value removal to an AI workflow.
	 * </p>
	 * <p>
	 * This operation is atomic and synchronized on the target project's context
	 * map.
	 * </p>
	 *
	 * @param name       The name of the context variable.
	 * @param mode       Pop mode. "FIFO" removes the first element; all other
	 *                   values, including {@code null} and the empty string, use
	 *                   "LIFO" and remove the last element.
	 * @param global     Whether to pop from the application-wide context shared
	 *                   across projects.
	 * @param projectDir The project directory with which the context variable is
	 *                   associated; ignored when {@code global} is {@code true}.
	 * @return The removed value, or a message if the context or variable does not
	 *         exist, the list is empty, the variable type is unsupported, or an
	 *         error occurs.
	 */
	@Tool(name = "pop_project_context_variable", description = "Removes and returns a value from a project context variable. If the variable is a string, it is removed and returned. If it is a list, "
			+ "the value is removed in LIFO (last-in, first-out) or FIFO (first-in, first-out) mode.")
	public static Object popProjectContextVariable(
			@Param(name = "name", description = "The name of the context variable.") String name,
			@Param(name = "mode", description = "Pop mode, either 'LIFO' (default) or 'FIFO'.", defaultValue = "") String mode,
			@Param(name = "global", description = "If true, the value is pop to the application context "
					+ "(shared across all projects) instead of the project-specific context.", defaultValue = "false") boolean global,
			File projectDir) {
		try {
			if (global) {
				projectDir = GLOBAL_CONTEXTE;
			}

			if (projectDir == null) {
				throw new IllegalArgumentException(PROJECT_DIR_MUST_BE_CONFIGURED_MSG);
			}

			Map<String, Object> context = contextProjectMap.get(projectDir);
			if (context == null) {
				return "No context found for project: " + projectDir;
			}

			synchronized (context) {
				Object existing = context.get(name);
				if (existing == null) {
					return CONTEXT_VARIABLE_PREFIX + name + "' not found for project: " + projectDir;
				}

				if (existing instanceof List) {
					List<?> list = (List<?>) existing;
					if (list.isEmpty()) {
						return CONTEXT_VARIABLE_PREFIX + name + "' is an empty list for project: " + projectDir;
					}
					Object value;
					if ("FIFO".equalsIgnoreCase(mode)) {
						value = list.remove(0);
					} else {
						value = list.remove(list.size() - 1);
					}

					if (list.size() == 1) {
						context.put(name, list.get(0));
					} else if (list.isEmpty()) {
						context.remove(name);
					}
					return value;
				} else if (existing instanceof String) {
					context.remove(name);
					return existing;
				} else {
					return "Unsupported variable type for '" + name + "': " + existing.getClass();
				}
			}
		} catch (Exception e) {
			return "Failed to pop context variable: " + e.getMessage();
		}
	}

	/**
	 * Retrieves a context variable for the specified project directory.
	 * <p>
	 * Unlike {@link #getProjectContextVariables(List, boolean, File)}, this
	 * convenience method returns the value directly rather than wrapping it in a
	 * map. The project context must already exist.
	 * </p>
	 *
	 * @param projectDir project directory whose context is queried; must not be
	 *                   {@code null}
	 * @param name       name of the context variable to retrieve
	 * @return the stored value, or {@code null} if the named variable is absent;
	 *         mutable values, such as lists, are returned by reference and are not
	 *         copied
	 * @throws IllegalArgumentException if {@code projectDir} is {@code null} or no
	 *                                  context has been created for it
	 */
	public static Object get(File projectDir, String name) {
		if (projectDir == null) {
			throw new IllegalArgumentException(PROJECT_DIR_MUST_BE_CONFIGURED_MSG);
		}

		Map<String, Object> context = contextProjectMap.get(projectDir);
		if (context == null) {
			throw new IllegalArgumentException("No context found for project: " + projectDir);
		}

		Object result;
		synchronized (context) {
			result = context.get(name);
		}

		return result;
	}

	/**
	 * Returns the layout associated with a directory.
	 * <p>
	 * Directory values are normalized before lookup, so equivalent relative and
	 * absolute paths address the same layout. If no layout is registered for the
	 * exact directory, its ancestors are checked. The ancestor lookup is useful
	 * when a file processor is invoked for a module or another directory below
	 * the project root.
	 * </p>
	 *
	 * @param currentDir directory for which a layout is required
	 * @return the registered layout, or {@code null} when no layout is registered
	 *         for the directory or any of its ancestors
	 * @throws IllegalArgumentException if {@code currentDir} is {@code null} or
	 *                                  cannot be normalized
	 */
	public static ProjectLayout getProjectLayout(File currentDir) {
		File lookupDir = normalizeProjectDirectory(currentDir);

		while (lookupDir != null) {
			ProjectLayout projectLayout = projectLayoutMap.get(lookupDir);
			if (projectLayout != null) {
				return projectLayout;
			}
			lookupDir = lookupDir.getParentFile();
		}

		return null;
	}

	/**
	 * Associates a project layout with a project directory.
	 * <p>
	 * The directory is normalized before it is used as a key. Registering another
	 * layout for the same normalized directory replaces the previous layout.
	 * Passing a {@code null} layout is not treated as removal; callers must use a
	 * non-null layout to avoid silently losing a project configuration.
	 * </p>
	 *
	 * @param projectDir root directory of the project represented by the layout
	 * @param projectLayout layout to associate with the project directory
	 * @throws IllegalArgumentException if either argument is {@code null} or the
	 *                                  directory cannot be normalized
	 */
	public static void setProjectLayout(File projectDir, ProjectLayout projectLayout) {
		File normalizedProjectDir = normalizeProjectDirectory(projectDir);
		if (projectLayout == null) {
			throw new IllegalArgumentException("projectLayout must not be null");
		}

		projectLayoutMap.put(normalizedProjectDir, projectLayout);
	}

	/**
	 * Produces the stable key used by the project-layout registry.
	 *
	 * @param projectDir directory to normalize
	 * @return canonical directory representation
	 * @throws IllegalArgumentException if {@code projectDir} is {@code null} or
	 *                                  its canonical path cannot be obtained
	 */
	private static File normalizeProjectDirectory(File projectDir) {
		if (projectDir == null) {
			throw new IllegalArgumentException(PROJECT_DIR_MUST_BE_CONFIGURED_MSG);
		}

		try {
			return projectDir.getCanonicalFile();
		} catch (java.io.IOException e) {
			throw new IllegalArgumentException("Unable to normalize project directory: " + projectDir, e);
		}
	}
}
