package org.machanism.machai.gw.processor;

import java.io.File;
import java.io.IOException;
import java.nio.file.FileSystems;
import java.nio.file.Path;
import java.nio.file.PathMatcher;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.apache.commons.io.FileUtils;
import org.apache.commons.io.filefilter.DirectoryFileFilter;
import org.apache.commons.io.filefilter.TrueFileFilter;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;
import org.machanism.macha.core.commons.configurator.Configurator;
import org.machanism.macha.core.commons.configurator.LayeredConfigurator;
import org.machanism.macha.core.commons.configurator.MutableConfigurator;
import org.machanism.machai.projectlayout.ProjectLayout;
import org.machanism.machai.projectlayout.ProjectProcessor;

/*@guidance: >>> ${guidances}/def-class-javadoc.md */
/**
 * Abstract base implementation for processors that traverse project directories
 * and perform work on their files and folders.
 *
 * <p>
 * Instances are configured with a project root and a layered configuration;
 * callers may additionally select a scan path, exclusion rules, and the number
 * of module-processing threads through the provided accessors.
 * </p>
 *
 * <p>
 * {@code AbstractFileProcessor} provides common functionality used by the
 * Ghostwriter CLI, such as:
 * </p>
 * <ul>
 * <li>Collecting files under a project directory while honoring configured
 * exclusions and project-layout exclusions,</li>
 * <li>Supporting optional include matching via {@link PathMatcher} and optional
 * exclusion patterns, and</li>
 * <li>Delegating per-file work to subclasses via
 * {@link #processFile(ProjectLayout, File)}.</li>
 * </ul>
 *
 * <p>
 * This class does not perform dependency resolution or builds; it operates on
 * the filesystem only. Subclasses can override the protected processing hooks
 * to supply their file-specific behavior.
 * </p>
 */
public abstract class AbstractFileProcessor extends ProjectProcessor {

	/**
	 * Root directory used to calculate project-relative paths during the current
	 * processing run.
	 */
	private File rootDir;

	/**
	 * Specifies a special scanning path or path pattern. This should be a relative
	 * path with respect to the current processing project. If an absolute path is
	 * provided, it must be located within the {@code rootDir}.
	 */
	private File path;

	/**
	 * Number of worker threads used for module processing. A value greater than one
	 * enables concurrent module processing; zero or one processes modules on the
	 * calling thread.
	 */
	private int threads;

	/**
	 * Indicates whether module discovery and recursive module processing are
	 * disabled for the current run.
	 */
	private boolean nonRecursive;

	/**
	 * Optional matcher that limits file or module processing to matching paths.
	 */
	private PathMatcher pathMatcher;

	/**
	 * Optional exact paths or path-pattern expressions excluded from traversal.
	 * Exact paths are compared with case-sensitive matching.
	 */
	private String[] excludes;

	/**
	 * Layered, mutable configuration source supplied to processor implementations.
	 */
	private final MutableConfigurator configurator;

	/**
	 * Maximum number of minutes to await module worker-pool termination before
	 * forcing shutdown.
	 */
	private long moduleThreadTimeoutMinutes = 60;

	/**
	 * Creates a new file processor.
	 *
	 * @param rootDir      root directory used as a base for relative paths
	 * @param configurator configuration source layered for use by implementations
	 */
	protected AbstractFileProcessor(File rootDir, Configurator configurator) {
		super();
		this.rootDir = rootDir;
		this.configurator = new LayeredConfigurator(configurator);
	}

	/**
	 * Scans the specified project directory, processes its modules unless
	 * non-recursive mode is enabled, and then processes files belonging to the
	 * parent project.
	 *
	 * @param projectDir the directory containing the project or module to scan
	 * @throws IOException           if a subclass encounters an error while reading
	 *                               or processing files
	 * @throws IllegalStateException if concurrent module processing fails or is
	 *                               interrupted
	 */
	@Override
	public void scanFolder(File projectDir) throws IOException {
		ProjectLayout projectLayout = getProjectLayout(projectDir);
		if (!isNonRecursive()) {
			List<String> modules = projectLayout.getModules();

			if (modules != null && !modules.isEmpty()) {
				if (threads > 1) {
					processModulesMultiThreaded(projectLayout, modules);
				} else {
					for (String module : modules) {
						processModule(projectDir, module);
					}
				}
			}
		}

		processParentFiles(projectLayout);
	}

	/**
	 * Processes all discovered modules concurrently.
	 *
	 * @param projectLayout layout for the parent project directory
	 * @param modules       relative paths of the modules to process
	 * @throws IllegalStateException if checked module-processing failure occurs,
	 *                               or the calling thread is interrupted while
	 *                               waiting for a module
	 */
	void processModulesMultiThreaded(ProjectLayout projectLayout, List<String> modules) {
		ExecutorService executor = Executors.newFixedThreadPool(threads);
		try {
			List<Future<Void>> futures = new ArrayList<>();
			for (String module : modules) {
				futures.add(executor.submit(() -> {
					processModule(projectLayout.getProjectDir(), module);
					return null;
				}));
			}

			for (Future<Void> future : futures) {
				try {
					future.get();
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
					throw new IllegalStateException("Thread interrupted while processing modules", e);
				} catch (ExecutionException e) {
					Throwable cause = e.getCause();
					if (cause instanceof IOException) {
						throw new IllegalStateException("Module processing failed.", cause);
					}
					if (cause instanceof RuntimeException) {
						throw (RuntimeException) cause;
					}
					throw new IllegalStateException("Module processing failed.", cause);
				}
			}
		} finally {
			shutdownExecutor(executor);
		}
	}

	/**
	 * Shuts down an {@link ExecutorService} and waits for termination for the
	 * configured timeout. If the timeout expires or this thread is interrupted,
	 * the executor is forcefully shut down. Interruption status is restored.
	 * <p>
	 * Sonar java:S1143/java:S1163 - do not throw from finally blocks; preserve the
	 * thread interruption status.
	 * </p>
	 *
	 * @param executor executor to stop (may be {@code null})
	 */
	void shutdownExecutor(ExecutorService executor) {
		if (executor == null) {
			return;
		}
		executor.shutdown();
		try {
			if (!executor.awaitTermination(getModuleThreadTimeoutMinutes(), TimeUnit.MINUTES)) {
				executor.shutdownNow();
			}
		} catch (InterruptedException e) {
			executor.shutdownNow();
			Thread.currentThread().interrupt();
		}
	}

	/**
	 * Checks whether {@code dir} is located in one of the project module
	 * directories.
	 *
	 * @param projectLayout layout containing module definitions
	 * @param dir           directory candidate
	 * @return {@code true} if {@code dir} is a module directory, otherwise
	 *         {@code false}
	 */
	public static boolean isModuleDir(ProjectLayout projectLayout, File dir) {
		List<String> modules = projectLayout.getModules();
		if (modules == null || modules.isEmpty() || dir == null) {
			return false;
		}

		String relativePath = ProjectLayout.getRelativePath(projectLayout.getProjectDir(), dir);

		return relativePath != null && Strings.CI.startsWithAny(relativePath, modules.toArray(new String[0]));
	}

	/**
	 * Determines whether the specified file should be included for processing based
	 * on exclusion rules, path matching patterns, and project structure.
	 *
	 * <p>
	 * The matching logic proceeds as follows:
	 * </p>
	 * <ol>
	 * <li>If the {@code file} is {@code null}, returns {@code false}.</li>
	 * <li>If a scan path is configured but no matcher is configured, returns
	 * whether {@code file} equals that scan path. This check occurs before the
	 * project-layout exclusion check.</li>
	 * <li>If the file is excluded by the project layout, returns
	 * {@code false}.</li>
	 * <li>Uses {@code pathMatcher} to check if the relative path matches the
	 * configured pattern.</li>
	 * <li>If it does not match and {@code path} is not {@code null}, performs a
	 * secondary match that attempts to resolve the scan directory against the file
	 * and re-check from the project root.</li>
	 * </ol>
	 *
	 * @param file          the file to check for inclusion
	 * @param projectLayout layout for the project containing the file
	 * @return {@code true} if the file matches all criteria for processing;
	 *         {@code false} otherwise
	 */
	protected boolean match(File file, ProjectLayout projectLayout) {
		File projectDir = projectLayout.getProjectDir();

		if (file == null) {
			return false;
		}

		if (path != null && pathMatcher == null) {
			return this.path != null && this.path.equals(file);
		}

		if (projectLayout.isExcludedPath(file)) {
			return false;
		}

		if (this.path != null && ProjectLayout.getRelativePath(this.path, file) == null) {
			return false;
		}

		if (pathMatcher != null) {

			String relativeProjectDir = ProjectLayout.getRelativePath(getRootDir(), projectDir);
			String relativePath = ProjectLayout.getRelativePath(projectDir, file);

			if (relativeProjectDir == null || relativePath == null) {
				return false;
			}

			String relativeScanPart = "./".equals(relativePath) ? "" : relativePath;
			String matchingPath = relativeProjectDir.isEmpty() ? relativePath + "."
					: relativeProjectDir + "/" + relativeScanPart;

			Path pathToMatch = new File(matchingPath).toPath();
			boolean result = pathMatcher.matches(pathToMatch) || pathMatcher.matches(new File(relativePath).toPath());
			if (result || this.path == null) {
				return result;
			}

			relativePath = ProjectLayout.getRelativePath(this.path, file);
			if (relativePath == null) {
				return false;
			}

			Path scanFilePath = this.path.toPath().resolve(relativePath);
			String relatedToRoot = ProjectLayout.getRelativePath(rootDir, scanFilePath.toFile());
			return relatedToRoot != null && pathMatcher.matches(new File(relatedToRoot).toPath());
		}

		return false;
	}

	/**
	 * Processes files associated with the parent project represented by the
	 * supplied layout. Subclasses may override this hook to provide the processing
	 * behavior.
	 *
	 * @param projectLayout project layout
	 * @throws IOException if a subclass encounters an error while processing parent
	 *                     files
	 */
	protected void processParentFiles(ProjectLayout projectLayout) throws IOException {
		// To be implemented by subclasses if needed
	}

	/**
	 * Processes one file in a project layout.
	 *
	 * @param projectLayout project layout
	 * @param file          file to process
	 * @throws IOException if a subclass cannot read or process the file
	 */
	protected void processFile(ProjectLayout projectLayout, File file) throws IOException {
		// To be implemented by subclasses
	}

	/**
	 * Recursively lists all entries under a directory, omitting entries that match
	 * the configured exclusion rules. Results are sorted deepest path first.
	 *
	 * @param projectDir directory to traverse
	 * @return matching files and directories, or an empty list if the argument is
	 *         {@code null} or is not a directory
	 * @throws IOException if a directory cannot be listed
	 */
	List<File> listFiles(File projectDir) throws IOException {
		if (projectDir == null || !projectDir.isDirectory()) {
			return Collections.emptyList();
		}

		File[] files = projectDir.listFiles();
		if (files == null) {
			throw new IOException("Unable to list files for directory: " + projectDir.getAbsolutePath());
		}

		List<File> result = new ArrayList<>();
		for (File file : files) {
			if (shouldIncludeInListFiles(projectDir, file)) {
				result.add(file);
				if (file.isDirectory()) {
					result.addAll(listFiles(file));
				}
			}
		}

		result.sort(Comparator.comparingInt((File f) -> pathDepth(f.getPath())).reversed());
		return result;
	}

	/**
	 * Determines whether an entry found in {@link #listFiles(File)} should be
	 * included.
	 *
	 * <p>
	 * Sonar java:S135 - reduce break/continue statements by isolating filtering.
	 * </p>
	 *
	 * @param projectDir project directory being traversed
	 * @param file       candidate entry
	 * @return {@code true} when the entry should be included
	 */
	boolean shouldIncludeInListFiles(File projectDir, File file) {
		String relativePathString = ProjectLayout.getRelativePath(projectDir, file);
		if (relativePathString == null) {
			return false;
		}
		Path relativePath = new File(relativePathString).toPath();

		return !shouldExcludePath(relativePath);
	}

	/**
	 * Determines whether a relative path matches any configured exclusion in
	 * {@link #excludes}. Entries beginning with {@code glob:} or {@code regex:}
	 * use the default filesystem's path-matcher syntax; other non-null entries are
	 * matched case-sensitively as exact paths or file names.
	 *
	 * @param path project-relative path
	 * @return {@code true} when excluded
	 */
	public boolean shouldExcludePath(Path path) {
		if (path == null || excludes == null) {
			return false;
		}
		for (String exclude : excludes) {
			if (exclude == null) {
				continue;
			}
			PathMatcher matcher = getPatternPath(exclude);
			if (matcher == null) {
				String relative = path.toString();
				if (Strings.CS.equals(relative, exclude) || Strings.CS.equals(path.getFileName().toString(), exclude)) {
					return true;
				}
			} else if (matcher.matches(path)) {
				return true;
			}
		}

		return false;
	}

	/**
	 * Adds a file to the result when it is not excluded and, when a matcher is
	 * supplied, its path matches that matcher. The matcher is applied to the file's
	 * {@link File#toPath() path}, while exclusions are checked against its path
	 * relative to {@code projectDir}.
	 *
	 * @param result     collection of matches
	 * @param matcher    optional path matcher
	 * @param projectDir project root used to calculate relative exclusion paths
	 * @param file       candidate file
	 */
	void addMatchingFile(List<File> result, PathMatcher matcher, File projectDir, File file) {
		String relativePath = ProjectLayout.getRelativePath(projectDir, file);
		if (relativePath != null && !shouldExcludePath(new File(relativePath).toPath())
				&& (matcher == null || matcher.matches(file.toPath()))) {
			result.add(file);
		}
	}

	/**
	 * Tests whether a scan pattern string uses the {@code glob:} or {@code regex:}
	 * path-matcher syntax.
	 *
	 * @param pattern scan directory argument
	 * @return {@code true} when the pattern uses a path-matcher prefix
	 */
	static boolean isPathPattern(String pattern) {
		return Strings.CI.startsWithAny(pattern, "glob:", "regex:");
	}

	/**
	 * Returns a {@link PathMatcher} when the provided string is a path pattern.
	 *
	 * @param path pattern candidate
	 * @return matcher or {@code null} when {@code path} is not a pattern
	 * @throws IllegalArgumentException if {@code path} contains an invalid
	 *                                  path-matcher expression
	 */
	static PathMatcher getPatternPath(String path) {
		if (StringUtils.isNotBlank(path) && isPathPattern(path)) {
			return FileSystems.getDefault().getPathMatcher(path);
		}

		return null;
	}

	/**
	 * Processes files and directories beneath the project directory in the
	 * supplied layout, skipping entries excluded by that layout.
	 *
	 * @param projectLayout layout describing sources, tests, docs, and modules
	 * @throws IllegalArgumentException if project files cannot be listed or
	 *                                  processed; underlying I/O failures are
	 *                                  wrapped in this exception
	 * @throws IOException              declared by the parent API; I/O failures
	 *                                  encountered while listing or processing are
	 *                                  wrapped in {@code IllegalArgumentException}
	 */
	@Override
	public void processFolder(ProjectLayout projectLayout) throws IOException {
		try {
			List<File> files = listFiles(projectLayout.getProjectDir());
			for (File file : files) {
				if (!projectLayout.isExcludedPath(file)) {
					processFile(projectLayout, file);
				}
			}
		} catch (IOException e) {
			throw new IllegalArgumentException("Unable to process project folder.", e);
		}
	}

	/**
	 * Finds all files/directories in the provided project folder that match a
	 * pattern.
	 *
	 * @param projectDir project root
	 * @param pattern    directory path, {@code glob:} matcher, or {@code regex:}
	 *                   matcher; relative directory paths are resolved against
	 *                   {@code projectDir}
	 * @return matching files/directories
	 * @throws IOException if directory traversal fails
	 * @throws IllegalArgumentException if {@code pattern} is an invalid path
	 *                                  matcher expression
	 */
	List<File> listFiles(File projectDir, String pattern) throws IOException {
		List<File> result = new ArrayList<>();
		File dir = new File(pattern);
		PathMatcher matcher = null;

		if (isPathPattern(pattern)) {
			matcher = FileSystems.getDefault().getPathMatcher(pattern);
			dir = projectDir;
		} else {
			if (!dir.isAbsolute()) {
				dir = new File(projectDir, pattern);
			}
		}

		List<File> files = new ArrayList<>(
				FileUtils.listFilesAndDirs(dir, TrueFileFilter.INSTANCE, DirectoryFileFilter.DIRECTORY));

		files.sort(Comparator.comparingInt((File f) -> pathDepth(f.getPath())).reversed());

		for (File file : files) {
			addMatchingFile(result, matcher, projectDir, file);
		}

		return result;
	}

	/**
	 * Computes the depth of a path for sorting.
	 *
	 * @param path input path
	 * @return number of path segments
	 */
	static int pathDepth(String path) {
		if (StringUtils.isBlank(path)) {
			return 0;
		}
		String normalized = path.replace("\\", "/");
		return normalized.split("/").length;
	}

	/**
	 * Processes files in a project directory matching a provided pattern or
	 * directory.
	 *
	 * @param layout      project layout
	 * @param filePattern directory path, {@code glob:}, or {@code regex:} pattern
	 * @throws IOException if matching files cannot be listed or processed
	 * @throws IllegalArgumentException if {@code filePattern} is an invalid path
	 *                                  matcher expression
	 */
	public void processProjectDir(ProjectLayout layout, String filePattern) throws IOException {
		List<File> files = listFiles(layout.getProjectDir(), filePattern);
		for (File file : files) {
			if (!layout.isExcludedPath(file)) {
				processFile(layout, file);
			}
		}
	}

	/**
	 * Configures the number of threads to be used for multi-threaded module
	 * processing.
	 *
	 * @param threads the number of concurrent threads to use; must be a positive
	 *                integer
	 * @throws IllegalArgumentException if the specified number of threads is less
	 *                                  than or equal to zero
	 */
	public void setThreads(int threads) {
		if (threads <= 0) {
			throw new IllegalArgumentException("The number of threads must be greater than zero.");
		}
		this.threads = threads;
	}

	/**
	 * Sets whether scanning is restricted to the current directory only.
	 *
	 * @param nonRecursive {@code true} to disable module recursion
	 */
	public void setNonRecursive(boolean nonRecursive) {
		this.nonRecursive = nonRecursive;
	}

	/**
	 * Returns the array of exclude patterns configured for this processor.
	 *
	 * @return the configured exclude array, or {@code null} if no array was set
	 */
	public String[] getExcludes() {
		return excludes;
	}

	/**
	 * Sets the paths and patterns to exclude during traversal. The supplied array
	 * is retained and returned by {@link #getExcludes()}.
	 *
	 * <p>
	 * Each entry may be:
	 * </p>
	 * <ul>
	 * <li>a {@code glob:} or {@code regex:} matcher expression</li>
	 * <li>an exact relative path (compared using {@link Strings#CS})</li>
	 * </ul>
	 *
	 * @param excludes exclude list
	 */
	public void setExcludes(String[] excludes) {
		this.excludes = excludes;
	}

	/**
	 * Returns the root directory used as a base for relative paths.
	 *
	 * @return root directory
	 */
	public File getRootDir() {
		return rootDir;
	}

	/**
	 * Returns whether recursion into modules/subdirectories is disabled.
	 *
	 * @return {@code true} when non-recursive mode is enabled
	 */
	public boolean isNonRecursive() {
		return nonRecursive;
	}

	/**
	 * Returns the timeout (in minutes) to wait for module processing completion
	 * during shutdown.
	 *
	 * @return shutdown timeout in minutes
	 */
	public long getModuleThreadTimeoutMinutes() {
		return moduleThreadTimeoutMinutes;
	}

	/**
	 * Sets the module processing shutdown timeout.
	 *
	 * @param moduleThreadTimeoutMinutes timeout in minutes; must be greater than 0
	 * @throws IllegalArgumentException if the timeout is not positive
	 */
	public void setModuleThreadTimeoutMinutes(long moduleThreadTimeoutMinutes) {
		if (moduleThreadTimeoutMinutes <= 0) {
			throw new IllegalArgumentException("moduleThreadTimeoutMinutes must be > 0");
		}
		this.moduleThreadTimeoutMinutes = moduleThreadTimeoutMinutes;
	}

	/**
	 * Sets the scan directory that originated the current match operation.
	 *
	 * @param path scan directory
	 */
	public void setPath(File path) {
		this.path = path;
	}

	/**
	 * Sets the path matcher used to include only matching files.
	 *
	 * @param pathMatcher matcher (may be {@code null} to disable matching)
	 */
	public void setPathMatcher(PathMatcher pathMatcher) {
		this.pathMatcher = pathMatcher;
	}

	/**
	 * Returns the scan directory used to derive match semantics.
	 *
	 * @return scan directory or {@code null}
	 */
	public File getPath() {
		return path;
	}

	/**
	 * Returns the matcher used to decide whether a file is included.
	 *
	 * @return matcher or {@code null} when matching is disabled
	 */
	public PathMatcher getPathMatcher() {
		return pathMatcher;
	}

	/**
	 * Returns the configuration source for this processor.
	 *
	 * @return configurator
	 */
	public MutableConfigurator getConfigurator() {
		return configurator;
	}
}
