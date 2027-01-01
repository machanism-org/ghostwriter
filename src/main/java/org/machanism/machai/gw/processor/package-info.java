
/*-
 * @guidance:
 * >>> ${guidances}/package-info-javadoc.md
 * - Describe all supported features based on javadoc information from:
 *     - AIFileProcessor
 *     - GuidanceProcessor
 *     - ActProcessor
 *     - Episodes
 */

/**
 * Provides project traversal and the provider-backed workflows used by
 * Ghostwriter: processing files with prompts, extracting inline guidance, and
 * executing named acts as ordered episodes.
 *
 * <h2>Project traversal</h2>
 * <p>
 * {@link AbstractFileProcessor} is the shared filesystem layer. It uses
 * {@link org.machanism.machai.projectlayout.ProjectLayout} to identify project
 * modules and supplies hooks for processing files, modules, and parent-project
 * content. Scans can be limited to a path or to a {@code glob:} or
 * {@code regex:} matcher, and can exclude exact paths or matching patterns.
 * Module recursion can be disabled; when a thread count greater than one is
 * configured, modules are processed by a fixed-size worker pool. The processor
 * also provides project-relative path handling and layered mutable
 * configuration.
 * </p>
 *
 * <h2>Provider-backed file processing</h2>
 * <p>
 * {@link AIFileProcessor} extends traversal with prompt preparation and
 * execution through a selected
 * {@link org.machanism.machai.process.provider.ProcessProvider}. It registers
 * discovered and explicitly added function tools, makes project-layout values
 * available to project-context tools, and supplies plain-text context for each
 * operation: the processed file's project-relative path, the operating-system
 * name, and, in non-interactive mode, an instruction not to ask questions.
 * </p>
 * <p>
 * A prompt may begin with YAML front matter delimited by {@code ---}.
 * {@code gw.model} selects a provider or model for that request;
 * {@code enabledTools} selects tools using a scalar, list, or mapping; and
 * {@code gw.interactive} controls interactive processing. String metadata is
 * resolved against configuration, and front-matter properties are also added
 * to layered configuration for lookup and substitution. The {@code errorHandling}
 * property, when configured, is passed to the provider. Values in the
 * {@code public.} and {@code default.public.} property groups can be substituted
 * into prompt text, for example {@code ${public.projectName}}.
 * </p>
 * <p>
 * A line beginning with {@link AIFileProcessor#FILE_INCLUDED_MARKER} includes
 * UTF-8 content from an HTTP or HTTPS URL or a {@code file://} path; relative
 * file paths are resolved against the project directory. Included content is
 * parsed recursively, so it may itself contain include markers. In interactive
 * mode, {@code .} exits processing, {@code >} accepts the current response and
 * continues without another provider prompt, and {@code >>} disables further
 * input and runs to completion.
 * </p>
 *
 * <h2>Inline guidance</h2>
 * <p>
 * {@link GuidanceProcessor} specializes file processing for source files
 * containing {@link GuidanceProcessor#GUIDANCE_TAG_NAME}. It discovers
 * {@link org.machanism.machai.gw.reviewer.Reviewer} implementations with
 * {@link java.util.ServiceLoader}, matches supported extensions without regard
 * to case, and uses the first registered reviewer for an extension. Reviewers
 * extract instructions while preserving guidance markers in their original
 * source locations. The processor sends the extracted instructions with its
 * bundled guidance rules. When a default prompt is configured, matching files
 * without a guidance marker (and the project directory) can also be processed
 * with that prompt. Its report contains project-relative paths and provider
 * messages; {@link GuidanceProcessor#getProcessedFiles()} reports the number of
 * successfully normalized processing responses.
 * </p>
 *
 * <h2>Acts and episodes</h2>
 * <p>
 * {@link ActProcessor} loads act definitions from built-in classpath TOML
 * resources, configured local directories, HTTP or HTTPS locations, or explicit
 * file paths. TOML definitions can provide instructions, prompt inputs,
 * fallback values under {@code default}, and inheritance through
 * {@code basedOn}. In supported child properties and prompts,
 * {@code ${super.value}} inserts the inherited value; {@code public.prompt}
 * exposes the command prompt to act templates. A command beginning with
 * {@code >} expands to the configured default task act (normally {@code task}).
 * Commands can select 1-based episodes with {@code #}, separate selected IDs
 * with commas, and append {@code !} to stop after selected episodes rather than
 * continuing in normal order. A trailing command prompt is made available to
 * the act.
 * </p>
 * <p>
 * Episode YAML front matter may set {@code enabledTools: auto} to request
 * provider-assisted tool selection; an {@code auto} mapping can provide a query
 * to guide selection. Selected tool names are cached per act episode.
 * {@link Episodes} stores ordered episode prompts and supports normal or
 * explicitly selected execution, callback-driven repetition, numeric jumps, and
 * jumps to first-level Markdown heading names. Selected identifiers are 1-based
 * and validated. Episode metadata is available through
 * {@link Episodes#getActInformation(int)}, and a jump to an unknown heading
 * raises {@link EpisodeNotFoundException}. {@link ActProcessor#getResults()}
 * exposes collected outputs, while {@link ActProcessor#getActProperties()}
 * exposes merged act properties.
 * </p>
 *
 * <h2>Command-line and shared metadata</h2>
 * <p>
 * {@link Ghostwriter} reads command-line options and configuration properties,
 * gives explicit command-line settings precedence, and selects guidance mode by
 * default or act mode with {@code --act}. It configures project, model,
 * instruction, exclusion, thread, and scan-path settings; supports continued
 * multi-line console input; and maps processing outcomes to exit codes.
 * {@link GWConstants} centralizes configuration keys and formatting values.
 * {@link ProjectContextKey} names operating-system, project identity, layout,
 * source, test, documentation, and module values stored for project-context
 * tools. {@link LoggingConfig} applies SimpleLogger settings from a classpath
 * properties resource.
 * </p>
 *
 * <h2>Typical usage</h2>
 * <pre>{@code
 * GuidanceProcessor guidance = new GuidanceProcessor(projectDir, "openai:model", configurator);
 * guidance.setInstructions("Follow the project's coding standards.");
 * guidance.scanDocuments(projectDir, "glob:**&#47;*.java");
 *
 * ActProcessor acts = new ActProcessor(projectDir, "openai:model", configurator);
 * acts.setAct("review#1,3! Check correctness and error handling");
 * acts.scanDocuments(projectDir, ".");
 * }</pre>
 *
 * @see AbstractFileProcessor
 * @see AIFileProcessor
 * @see GuidanceProcessor
 * @see ActProcessor
 * @see Episodes
 */
package org.machanism.machai.gw.processor;
