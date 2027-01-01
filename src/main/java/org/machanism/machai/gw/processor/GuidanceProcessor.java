package org.machanism.machai.gw.processor;

import java.io.File;
import java.io.IOException;
import java.nio.file.PathMatcher;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.ResourceBundle;
import java.util.ServiceLoader;
import java.util.concurrent.atomic.AtomicInteger;

import org.apache.commons.io.FilenameUtils;
import org.apache.commons.lang3.StringUtils;
import org.machanism.macha.core.commons.configurator.Configurator;
import org.machanism.machai.gw.reviewer.Reviewer;
import org.machanism.machai.gw.tools.CommandFunctionTools;
import org.machanism.machai.gw.tools.FileFunctionTools;
import org.machanism.machai.gw.tools.WebFunctionTools;
import org.machanism.machai.process.provider.ProcessProvider;
import org.machanism.machai.projectlayout.ProjectLayout;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/*@guidance: >>> ${guidances}/def-class-javadoc.md 
 * Class javadoc should describe supported functionality and provide examples to use it.
 * If the method used as Javadoc documentation is not public or protected, the method name should not be specified.
 * Functionality:
 *  - describe supported special markers, see javadoc for following constants:
 *  	- GUIDANCE_TAG_NAME
 */
/**
 * Scans project files for inline guidance comments and sends the extracted
 * instructions to the configured AI provider. Files and modules are selected
 * using the configured scan path; supported file types are handled by
 * {@link Reviewer} implementations discovered through {@link ServiceLoader}.
 * When a default prompt is configured, matching files without an explicit
 * guidance comment can be processed with that prompt instead.
 * <p>
 * The supported special marker is {@link #GUIDANCE_TAG_NAME}. A reviewer
 * recognizes comments containing this marker as mandatory instructions for the
 * provider. The marker comment is retained in its original source location so
 * that later scans can find it again. Processing results are available from
 * {@link #getReport()} as relative file paths and provider messages, and the
 * number of successfully processed files is available from
 * {@link #getProcessedFiles()}.
 * </p>
 * <h2>Usage</h2>
 * <p>
 * Given a configured {@link Configurator}, project root, and
 * {@link ProjectLayout}, a scan can be started as follows:
 * </p>
 * <pre>{@code
 * GuidanceProcessor processor = new GuidanceProcessor(projectRoot, "my-model", configurator);
 * processor.scanDocuments(projectRoot, null);
 * List<Map<String, Object>> report = processor.getReport();
 * }</pre>
 * <p>
 * A supported source file can provide instructions with a comment such as:
 * </p>
 * <pre>{@code
 * /*
 *  * &#64;guidance: Keep this class documented and ensure examples compile.
 * *&#47;
 * public class App {
 * }
 * }</pre>
 */
public class GuidanceProcessor extends AIFileProcessor {

	/**
	 * Logger used to record processor initialization and provider output.
	 */
	private static final Logger logger = LoggerFactory.getLogger(GuidanceProcessor.class);

	/**
	 * Special comment marker used to identify guidance blocks inside supported
	 * files.
	 * <p>
	 * A guidance block begins with this marker and contains mandatory processing
	 * instructions for the AI provider. For example, Java reviewers can extract
	 * comments that start with {@code /*@guidance:} and pass their contents to this
	 * processor. The marker itself must remain unchanged in processed files so
	 * future runs can discover the same guidance.
	 * </p>
	 */
	public static final String GUIDANCE_TAG_NAME = "@" + "guidance:";

	/**
	 * Fully qualified names of the built-in function-tool implementations enabled
	 * when a provider has not been configured with any tools.
	 */
	private static final String[] DEFAULT_TOOLS = {
			CommandFunctionTools.class.getName(),
			FileFunctionTools.class.getName(),
			WebFunctionTools.class.getName()
	};

	/**
	 * Resource bundle that supplies the default system instructions and guidance
	 * rules used when no explicit instructions are configured.
	 */
	final ResourceBundle promptBundle = ResourceBundle.getBundle("document-prompts");

	/**
	 * Reviewers indexed by normalized, dot-free lower-case file extension.
	 */
	private final Map<String, Reviewer> reviewerMap = new HashMap<>();

	/**
	 * Provider results accumulated during this processor instance's lifetime. Each
	 * entry contains the relative file path and the provider message.
	 */
	private final List<Map<String, Object>> report = new ArrayList<>();

	/**
	 * Number of files for which processing has been attempted successfully.
	 */
	private final AtomicInteger processedFilesCounter = new AtomicInteger(0);

	/**
	 * Constructs a new {@code GuidanceProcessor} for processing files with guidance
	 * tags.
	 * <p>
	 * Initializes the processor with the specified root directory, GenAI model
	 * identifier, and configuration. Logs the root directory and GenAI model (if
	 * provided), and loads reviewer information for guidance processing.
	 * </p>
	 *
	 * @param rootDir      the root directory to scan for files
	 * @param genai        the GenAI model identifier to use for processing (may be
	 *                     {@code null})
	 * @param configurator the configuration object for property resolution and
	 *                     runtime settings
	 */
	public GuidanceProcessor(File rootDir, String genai, Configurator configurator) {
		super(rootDir, configurator, genai);
		logger.info("File processing root directory: {}, Model: {}", rootDir, genai);
		loadReviewers();
	}

	/**
	 * Loads file reviewers via the {@link ServiceLoader} registry, mapping each
	 * supported normalized extension to the first reviewer that declares it.
	 */
	void loadReviewers() {
		reviewerMap.clear();

		ServiceLoader<Reviewer> reviewerServiceLoader = ServiceLoader.load(Reviewer.class);
		for (Reviewer reviewer : reviewerServiceLoader) {
			String[] extensions = reviewer.getSupportedFileExtensions();
			for (String extension : extensions) {
				String key = normalizeExtensionKey(extension);
				if (key != null) {
					reviewerMap.putIfAbsent(key, reviewer);
				}
			}
		}
	}

	/**
	 * Normalizes a file extension (with or without a leading dot) into a lower-case
	 * lookup key.
	 *
	 * @param extension the extension to normalize (e.g., {@code "java"} or
	 *                  {@code ".java"})
	 * @return normalized key, or {@code null} if the input is blank
	 */
	static String normalizeExtensionKey(String extension) {
		String value = StringUtils.trimToNull(extension);
		if (value == null) {
			return null;
		}
		if (value.startsWith(".")) {
			value = value.substring(1);
		}
		return value.toLowerCase();
	}

	/**
	 * Applies path matching while preserving default-guidance behavior when no path
	 * matcher is configured. In that case, all files are eligible when no default
	 * prompt exists; otherwise only the project directory is eligible.
	 *
	 * @param file          candidate file/directory
	 * @param projectLayout current project layout
	 * @return {@code true} when the candidate should be processed
	 */
	@Override
	protected boolean match(File file, ProjectLayout projectLayout) {

		file = new File(ProjectLayout.getRelativePath(getRootDir(), file));

		File projectDir = projectLayout.getProjectDir();
		boolean result = false;

		PathMatcher pathMatcher = getPathMatcher();

		if (pathMatcher != null && getPath() == null) {
			result = pathMatcher.matches(file.toPath());
		} else if (pathMatcher == null) {
			result = getDefaultPrompt() == null || Objects.equals(file, projectDir);
		} else {
			result = super.match(file, projectLayout);
		}

		return result && shouldIncludeInListFiles(projectDir, file);
	}

	/**
	 * Processes a module directory after determining whether it is relevant to the
	 * configured scan path.
	 *
	 * <p>
	 * When a scan directory or pattern is configured, modules are only processed
	 * when the module itself matches or contains the scan directory.
	 * </p>
	 *
	 * @param projectDir parent project directory
	 * @param module     module relative path
	 * @throws IOException if scanning the module fails
	 */
	@Override
	protected void processModule(File projectDir, String module) throws IOException {
		if (getPath() != null) {
			File moduleDir = new File(projectDir, module);
			ProjectLayout projectLayout = getProjectLayout(moduleDir);

			String relativePath = ProjectLayout.getRelativePath(moduleDir, getPath());
			if (match(moduleDir, projectLayout) || relativePath != null) {
				super.processModule(projectDir, module);
			}
		} else {
			super.processModule(projectDir, module);
		}
	}

	/**
	 * Processes files and folders under the parent project directory, excluding
	 * module directories. A matching project directory is additionally processed
	 * with the default prompt when one is configured.
	 *
	 * @param projectLayout project layout whose parent files are scanned
	 * @throws IOException if listing or processing a child cannot be completed
	 */
	@Override
	protected void processParentFiles(ProjectLayout projectLayout) throws IOException {
		File projectDir = projectLayout.getProjectDir();

		List<File> children = projectLayout.listFiles(projectDir);
		if (children == null || children.isEmpty()) {
			File[] listedChildren = projectDir.listFiles();
			if (listedChildren != null && listedChildren.length > 0) {
				children = new ArrayList<>(Arrays.asList(listedChildren));
			}
			if (children == null) {
				children = new ArrayList<>();
			}
		}
		children.removeIf(child -> isModuleDir(projectLayout, child) || !match(child, projectLayout));

		for (File child : children) {
			processFile(projectLayout, child);
		}

		processDefaultGuidance(projectLayout, projectDir);
	}

	/**
	 * Processes the project directory with the configured default prompt when the
	 * directory matches the active scan criteria.
	 *
	 * @param projectLayout project layout used for matching and processing
	 * @param projectDir    project directory to process
	 */
	private void processDefaultGuidance(ProjectLayout projectLayout, File projectDir) {
		boolean match = match(projectDir, projectLayout);

		if (match && getDefaultPrompt() != null) {
			String perform = process(projectLayout, projectDir, getDefaultPrompt());
			if (StringUtils.isNoneBlank(perform)) {
				logger.info(AIFileProcessor.LOG_OUTPUT_PREFIX, AIFileProcessor.prettyPrintIfJson(perform));
			}
		}
	}

	/**
	 * Extracts guidance for a file and, when present, performs provider processing.
	 * When the file has no guidance, the configured default prompt is used instead.
	 *
	 * @param projectLayout project layout
	 * @param file          file to process
	 * @throws IOException if reading the file or provider execution fails
	 */
	@Override
	protected void processFile(ProjectLayout projectLayout, File file) throws IOException {
		String perform = null;

		File projectDir = projectLayout.getProjectDir();
		if (match(file, projectLayout)) {
			String guidance = parseFile(projectDir, file);

			String guidanceRules = promptBundle.getString("guidance_rules");
			if (guidance != null) {
				perform = process(projectLayout, file, getInstructions(), guidanceRules, guidance);
				perform = defaultReport(projectLayout, file, perform);

			} else if (getDefaultPrompt() != null) {
				perform = process(projectLayout, file, getInstructions(), getDefaultPrompt());
				perform = defaultReport(projectLayout, file, perform);
			}
		}

		if (StringUtils.isNoneBlank(perform)) {
			logger.info(AIFileProcessor.LOG_OUTPUT_PREFIX, AIFileProcessor.prettyPrintIfJson(perform));
			Map<String, Object> resultMap = new HashMap<>();
			resultMap.put("file", ProjectLayout.getRelativePath(getRootDir(), file));
			resultMap.put("message", perform);
			getReport().add(resultMap);
		}
	}

	/**
	 * Normalizes an empty provider response and increments the processed-file
	 * counter.
	 *
	 * @param projectLayout project layout associated with the file; retained for
	 *                      processing-context compatibility
	 * @param file          file being counted; retained for processing-context
	 *                      compatibility
	 * @param perform       provider response
	 * @return the provider response, or {@code "OK"} when it is blank
	 */
	private String defaultReport(ProjectLayout projectLayout, File file, String perform) {

		if (StringUtils.isBlank(perform)) {
			perform = "OK";
		}

		processedFilesCounter.incrementAndGet();

		return perform;
	}

	/**
	 * Composes the final prompt, dispatches it to the configured provider, and adds
	 * the resulting message to this processor's report.
	 *
	 * @param projectLayout project layout
	 * @param file          file currently being processed
	 * @param guidance      extracted guidance and/or default guidance
	 * @return provider output, or {@code null} when the provider produces no result
	 */
	@Override
	public String process(ProjectLayout projectLayout, File file, String guidance) {

		String instructions = getInstructions();
		String guidanceRules = promptBundle.getString("guidance_rules");

		String result = super.process(projectLayout, file, instructions, guidanceRules, guidance);
		Map<String, Object> resultMap = new HashMap<>();
		resultMap.put("file", ProjectLayout.getRelativePath(getRootDir(), file));
		resultMap.put("message", Objects.toString(result, "Guidanced file processing finished."));
		getReport().add(resultMap);

		return result;
	}

	/**
	 * Returns the current base instructions used for processing. If no explicit
	 * instructions are configured, this method returns the bundled guidance system
	 * instructions.
	 * 
	 * @return the configured instruction text
	 */
	public String getInstructions() {
		String instructions = promptBundle.getString("guidance_sys_instructions");

		String userInstructions = super.getInstructions();
		if (userInstructions != null) {
			instructions = String.format(instructions, "# User Instruction\n\n" + userInstructions);
		} else {
			instructions = String.format(instructions, "");
		}

		return instructions;
	}

	/**
	 * Uses a {@link Reviewer} (based on file extension) to extract guidance.
	 *
	 * @param projectDir project root directory
	 * @param file       file being parsed
	 * @return guidance text, or {@code null} if the file type is not supported
	 * @throws IOException if the file cannot be read
	 */
	String parseFile(File projectDir, File file) throws IOException {
		if (!file.isFile()) {
			return null;
		}

		String extension = FilenameUtils.getExtension(file.getName());
		Reviewer reviewer = getReviewerForExtension(extension);
		if (reviewer == null) {
			return null;
		}

		return reviewer.perform(projectDir, file);
	}

	/**
	 * Resolves a reviewer for a given file extension after normalizing the
	 * extension to the key format used by the reviewer registry.
	 *
	 * @param extension file extension (with or without a dot)
	 * @return reviewer, or {@code null} if none is registered for that extension
	 */
	Reviewer getReviewerForExtension(String extension) {
		String key = normalizeExtensionKey(extension);
		if (key == null) {
			return null;
		}
		return reviewerMap.get(key);
	}

	/**
	 * Configures provider tools, expanding the {@code "auto"} shortcut to the
	 * built-in command, file, and web function-tool classes before delegating to
	 * the base processor.
	 *
	 * @param instructions provider system instructions
	 * @param prompts      prompts to provide to the provider
	 * @param provider     configured GenAI provider
	 * @param tools        requested tool class names
	 */
	@Override
	protected void applyTools(String instructions, String[] prompts, ProcessProvider provider, String[] tools) {

		super.applyTools(instructions, prompts, provider, tools);

		if (provider.getToolNames().isEmpty()) {
			tools = DEFAULT_TOOLS;
			super.applyTools(instructions, prompts, provider, tools);
		}
	}

	/**
	 * Scans the requested project location and logs the number of files processed
	 * after the scan completes.
	 *
	 * @param projectDir project directory to scan
	 * @param path       optional file or directory path relative to the project
	 *                   directory
	 * @throws IOException if the scan cannot be completed
	 */
	@Override
	public void scanDocuments(File projectDir, String path) throws IOException {
		super.scanDocuments(projectDir, path);
		logger.info("Total files processed: {}", getProcessedFiles());
	}

	/**
	 * Returns the mutable list of processing results collected so far.
	 *
	 * @return result entries containing {@code "file"} and {@code "message"} values
	 */
	public List<Map<String, Object>> getReport() {
		return report;
	}

	/**
	 * Returns the total number of files processed.
	 *
	 * @return the current count of processed files
	 */
	public int getProcessedFiles() {
		return processedFilesCounter.get();
	}

}
