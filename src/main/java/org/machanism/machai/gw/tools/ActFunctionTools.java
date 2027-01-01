package org.machanism.machai.gw.tools;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.UUID;

import org.apache.commons.lang3.StringUtils;
import org.machanism.macha.core.commons.configurator.Configurator;
import org.machanism.macha.core.commons.configurator.LayeredConfigurator;
import org.machanism.macha.core.commons.configurator.MutableConfigurator;
import org.machanism.macha.core.commons.configurator.Substitutor;
import org.machanism.machai.gw.processor.ActProcessor;
import org.machanism.machai.gw.processor.GWConstants;
import org.machanism.machai.gw.processor.GuidanceProcessor;
import org.machanism.machai.process.tools.EndTaskException;
import org.machanism.machai.process.tools.FunctionTools;
import org.machanism.machai.process.tools.Param;
import org.machanism.machai.process.tools.Prompt;
import org.machanism.machai.process.tools.SupportedFor;
import org.machanism.machai.process.tools.Tool;
import org.machanism.machai.projectlayout.ProjectLayout;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/*@guidance: >>> ${guidances}/def-class-javadoc.md */
/**
 * Provides function tools for managing and executing Ghostwriter Acts within a
 * project.
 * <p>
 * This class exposes methods for:
 * <ul>
 * <li>Loading Act template details (including instructions, input templates,
 * and configuration options)</li>
 * <li>Asynchronously performing an Act and storing the result for later
 * retrieval</li>
 * <li>Retrieving the result of a previously started Act by process ID</li>
 * <li>Supplying prompt templates for Act execution</li>
 * </ul>
 * </p>
 * <p>
 * Acts are reusable, named workflows or actions defined in the project or
 * classpath. This class supports both custom and built-in Act definitions, and
 * handles asynchronous execution and result management using temporary files
 * and process IDs.
 * </p>
 * <p>
 * Methods in this class are typically invoked by an AI provider or workflow
 * engine to enable dynamic, tool-augmented project automation.
 * </p>
 *
 * @author Viktor Tovstyi
 */
@SupportedFor(excludes = GuidanceProcessor.class)
public class ActFunctionTools implements FunctionTools {

	/** Directory below the runtime temporary directory that stores Act results. */
	private static final String ACT_FOLDER_NAME = "act";
	/** Response-map key that identifies the asynchronous Act execution status. */
	private static final String STATUS_KEY = "status";

	/** Logger for Act execution lifecycle events and diagnostics. */
	private static final Logger logger = LoggerFactory.getLogger(ActFunctionTools.class);

	/** Resource bundle that supplies MCP prompt templates for Act execution. */
	final ResourceBundle mcpPromptBundle = ResourceBundle.getBundle("mcp-prompts");

	/**
	 * Creates an Act-function tool and initializes its MCP prompt-template bundle.
	 */
	public ActFunctionTools() {
		// The prompt bundle is initialized when this tool instance is created.
	}

	/**
	 * AI functional tool that loads the details of a specific Act template,
	 * including its instructions, input template, and configuration options. It
	 * searches both project-specific and built-in Act definitions and reports the
	 * matching definitions to the caller.
	 *
	 * @param actName      The name of the Act to load.
	 * @param projectDir   The project directory containing custom Act definitions.
	 * @param configurator The configuration used to locate custom Act definitions;
	 *                     its Acts-location setting is used when searching the
	 *                     project.
	 * @return A map containing the matching custom and/or built-in Act details,
	 *         keyed by {@code custom} and/or {@code built-in}.
	 * @throws IOException           If an error occurs while loading an Act
	 *                               definition.
	 * @throws FileNotFoundException If no custom or built-in definition matches the
	 *                               requested Act name.
	 */
	@Tool(name = "get_act_details", description = "Loads the details of a specific Act template, including its instructions, input template, and "
			+ "configuration options. Useful for inspecting or editing Act definitions.")
	public Object getActDetails(
			@Param(name = "name", description = "The name of the Act to load.") String actName,
			File projectDir,
			Configurator configurator)
			throws IOException {
		actName = StringUtils.substringBefore(actName, "#");
		actName = StringUtils.substringBefore(actName, " ");

		Map<String, Object> result = new HashMap<>();

		Map<String, Object> prop1 = new HashMap<>();
		String acts = configurator.get(GWConstants.ACTS_LOCATION_PROP_NAME, null);
		if (ActProcessor.tryLoadActFromDirectory(prop1, actName, acts, projectDir) != null) {
			result.put("custom", prop1);
		}

		Map<String, Object> prop2 = new HashMap<>();
		if (ActProcessor.tryLoadActFromClasspath(prop2, actName) != null) {
			result.put("built-in", prop2);
		}

		if (result.isEmpty()) {
			throw new FileNotFoundException(actName);
		}

		return result;
	}

	/**
	 * Runs an Act in the background and persists its result for later polling.
	 *
	 * @param actProcessor processor configured for the Act whose results are
	 *                     persisted
	 * @param projectDir   project directory to scan
	 * @param path         scan path supplied to the processor
	 * @param actName      Act name used in completion logging
	 * @param tempFile     file that receives the serialized result; it is created
	 *                     if it does not already exist
	 * @throws IllegalArgumentException If an I/O error occurs while creating the
	 *                                  result file, scanning the project, or writing
	 *                                  the serialized result; the I/O error is
	 *                                  wrapped in this exception.
	 */
	private void saveAsyncActResult(ActProcessor actProcessor, File projectDir, String path, String actName,
			File tempFile) {
		try {
			tempFile.createNewFile();
			try (ObjectOutputStream output = new ObjectOutputStream(new FileOutputStream(tempFile))) {
				actProcessor.scanDocuments(projectDir, path);
				logActCompletion(actName);
				output.writeObject(actProcessor.getResults());
			}
		} catch (IOException ex) {
			throw new IllegalArgumentException(ex);
		}
	}

	/**
	 * Writes the Act completion banner when INFO logging is enabled.
	 *
	 * @param actName completed Act name used in the lifecycle log message
	 */
	private void logActCompletion(String actName) {
		if (logger.isInfoEnabled()) {
			logger.info("{}", StringUtils.center(" End Act: " + actName + " ", GWConstants.LOG_LINE_LENGTH, "-"));
		}
	}

	/**
	 * AI functional tool that performs the specified Act by name.
	 * <p>
	 * Use this tool to trigger a predefined action or workflow identified by the
	 * given Act name. This method supports both synchronous and asynchronous
	 * execution modes based on the {@code async} parameter.
	 * </p>
	 *
	 * @param actName    The name of the Act to perform.
	 * @param projectDir The project directory where the Act will be executed and
	 *                   whose absolute path is used as the default scan path.
	 * @param properties Act properties to override default configuration values;
	 *                   values may reference existing configuration settings, and
	 *                   the map may be {@code null}.
	 * @param async      If {@code true}, the Act will be executed asynchronously,
	 *                   and the method will return immediately with a process ID.
	 *                   If {@code false}, the Act will be executed synchronously,
	 *                   and the method will return the Act's result.
	 * @param config     The base configuration object layered with the supplied
	 *                   property overrides.
	 * @return A response object containing the Act's result (for synchronous
	 *         execution) or a process ID and status (for asynchronous execution).
	 * @throws IOException If an error occurs during Act processing.
	 */
	@Tool(name = "perform_act", description = "Performs the specified Act by name immediately. Execute this tool directly upon user request to run the predefined action or workflow without requiring any additional actions or confirmation.")
	public Object performAct(
			@Param(name = "name", description = "The name of the Act to perform.") String actName,
			@Param(name = "properties", description = "Required configuration parameters needed to execute the Act, overriding any default values.", defaultValue = Param.NULL) Map<String, String> properties,
			@Param(name = "async", description = "If true (default), the function tool will be executed asynchronously as a long-running action (useful for MCP server execution)."
					+ " If false, it will be executed synchronously.", defaultValue = "true") boolean async,
			File projectDir,
			Configurator config)
			throws IOException {

		MutableConfigurator configurator = new LayeredConfigurator(config);

		if (properties != null) {
			for (Map.Entry<String, String> e : properties.entrySet()) {
				String value = Substitutor.replace(e.getValue(), configurator);
				configurator.set(e.getKey(), value);
			}
		} else {
			properties = new HashMap<>();
		}

		String model = configurator.get(GWConstants.MODEL_PROP_NAME, null);

		if (configurator.get(GWConstants.PATH_PROP_NAME, null) == null) {
			configurator.set(GWConstants.PATH_PROP_NAME,
					configurator.get(GWConstants.PATH_PROP_NAME, projectDir.getAbsolutePath()));
		}

		ActProcessor actProcessor = new ActProcessor(projectDir, model, configurator);

		String gwPath = configurator.get(GWConstants.PATH_PROP_NAME, null);
		gwPath = properties.getOrDefault(GWConstants.PATH_PROP_NAME, gwPath);
		if (gwPath != null) {
			actProcessor.getActProperties().put(GWConstants.PATH_PROP_NAME, gwPath);
		}

		String defaultValue = configurator.get(GWConstants.ACTS_LOCATION_PROP_NAME, null);
		String actsLocation = properties.getOrDefault(GWConstants.ACTS_LOCATION_PROP_NAME, defaultValue);
		actProcessor.setActsLocation(actsLocation);
		actProcessor.setAct(actName);

		String path = configurator.get(GWConstants.PATH_PROP_NAME, projectDir.getAbsolutePath());

		if (logger.isInfoEnabled()) {
			logger.info("{}", StringUtils.center(" Act: " + actName + " ", GWConstants.LOG_LINE_LENGTH, "-"));
		}

		Object result;
		if (async) {
			final String processId = UUID.randomUUID().toString();
			final String tempDir = ProjectLayout.getTempDir();
			final File tempFile = new File(tempDir, getFileName(processId));
			tempFile.getParentFile().mkdirs();
			Thread backgroundThread = new Thread(
					() -> saveAsyncActResult(actProcessor, projectDir, path, actName, tempFile),
					"act-processing-" + processId);
			backgroundThread.start();

			Map<String, Object> response = new HashMap<>();
			response.put("process_id", processId);
			response.put(STATUS_KEY, "processing");
			result = response;

		} else {
			try {
				actProcessor.scanDocuments(projectDir, path);

			} catch (EndTaskException e) {
				if (StringUtils.isNotBlank(e.getMessage())) {
					actProcessor.addResults(e.getMessage());
				}
			}

			logActCompletion(actName);
			result = actProcessor.getResults();
		}

		return result;
	}

	/**
	 * Builds the project-temporary relative file name for an Act result.
	 *
	 * @param processId asynchronous execution identifier used as the result-file
	 *                  name
	 * @return result file name relative to the temporary directory
	 */
	private String getFileName(final String processId) {
		return ACT_FOLDER_NAME + "/" + processId + ".tmp";
	}

	/**
	 * AI functional tool that retrieves the result of a previously started Act by
	 * its process identifier.
	 * <p>
	 * This method reconstructs the path to the temporary file where the Act result
	 * was stored, using the provided process identifier and the project's temporary
	 * directory. If the result file has been created but is still being written, it
	 * returns a processing status. Once the serialized result is available, it
	 * returns a completed status and the result. A missing result file causes a
	 * {@link FileNotFoundException}.
	 * </p>
	 *
	 * @param processId The process identifier returned when the Act was started and
	 *                  used to identify the result file.
	 * @return A map containing:
	 *         <ul>
	 *         <li><b>status</b>: "done" if the result is available, "processing"
	 *         otherwise.</li>
	 *         <li><b>result</b>: The Act result object if available.</li>
	 *         <li><b>message</b>: An informational message if the result is not
	 *         ready.</li>
	 *         </ul>
	 * @throws IOException            If there is an error reading the result from
	 *                                the temporary file.
	 * @throws ClassNotFoundException If the serialized result contains an
	 *                                unavailable class.
	 */
	@Tool(name = "get_act_result", description = "Retrieves the result of a previously started Act by process ID.")
	public Map<String, Object> getActResult(
			@Param(name = "process_id", description = "The process_id returned when the Act was started.") String processId)
			throws IOException, ClassNotFoundException {
		Map<String, Object> response = new HashMap<>();

		String tempDir = ProjectLayout.getTempDir();
		String fileName = getFileName(processId);
		File tempFile = new File(tempDir, fileName);

		if (!tempFile.exists()) {
			throw new FileNotFoundException("The file for processId: `" + processId + "` not found.");
		}

		Object result;
		try (ObjectInputStream ois = new ObjectInputStream(new FileInputStream(tempFile))) {
			result = ois.readObject();
			response.put(STATUS_KEY, "done");
			response.put("result", result);

		} catch (java.io.EOFException e) {
			response.put(STATUS_KEY, "processing");
			response.put("message", "Result is not ready yet or file does not exist.");
		}

		return response;
	}

	/**
	 * AI prompt template that instructs the caller to execute an Act identified by
	 * name. The returned template is resolved from the MCP prompt resource bundle.
	 *
	 * @param actName The name of the Act to perform. The current resource-bundle
	 *                template is generic and does not interpolate this value.
	 * @return The prompt template used to perform the Act. The template is loaded
	 *         from the {@code process_act} resource-bundle entry.
	 */
	@Prompt(name = "Perform Act", description = "Executes the specified act based on the provided name parameter.")
	public String actPrompts(@Param(name = "name", description = "The name of the Act to perform.") String actName) {
		return mcpPromptBundle.getString("process_act");
	}

}
