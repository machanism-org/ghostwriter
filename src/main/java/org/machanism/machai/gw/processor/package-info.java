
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
 * Provides the project traversal, provider-backed prompt processing, inline
 * guidance, and named-act execution used by Ghostwriter.
 *
 * <p>
 * The package separates filesystem traversal from AI workflows.
 * {@link AbstractFileProcessor} discovers project modules through
 * {@link org.machanism.machai.projectlayout.ProjectLayout}, traverses project
 * files, applies exact-path or {@code glob:}/{@code regex:} matching and
 * exclusions, and optionally processes modules with a bounded worker pool.
 * Subclasses supply file, module, and parent-directory behavior while sharing
 * project-relative path handling and layered mutable configuration. Recursive
 * module discovery can be disabled, and scans may be limited to configured
 * paths or patterns.
 * </p>
 *
 * <h2>Provider-backed file processing</h2>
 * <p>
 * {@link AIFileProcessor} builds on the traversal layer and delegates prompt
 * execution to a selected
 * {@link org.machanism.machai.process.provider.ProcessProvider}. It registers
 * discovered and explicitly added function tools, stores project-layout values
 * for context tools, and supplies provider context containing the processed
 * project-relative path, operating-system name, and (in non-interactive mode) an
 * instruction not to ask questions. Prompts can begin with YAML front matter:
 * {@code gw.model} chooses a provider or model for the request;
 * {@code enabledTools} accepts a scalar, list, or mapping; and
 * {@code gw.interactive} controls interactive processing. String metadata is
 * resolved against configuration, other properties are added to the layered
 * configuration for lookup and substitution, and {@code errorHandling} is passed
 * to the provider when configured.
 * </p>
 * <p>
 * A line beginning with {@link AIFileProcessor#FILE_INCLUDED_MARKER} includes
 * UTF-8 content from an HTTP or HTTPS URL or a project-relative
 * {@code file://} reference. Included content is parsed recursively. Public
 * configuration groups named by
 * {@link AIFileProcessor#PUBLIC_PROP_GROUP_NAME} are available to prompt
 * templates, for example {@code ${public.projectName}}. In interactive mode,
 * {@code .} terminates processing, {@code >} accepts the current response and
 * continues without another provider prompt, and {@code >>} disables further
 * input and runs to completion.
 * </p>
 *
 * <h2>Inline guidance workflow</h2>
 * <p>
 * {@link GuidanceProcessor} specializes provider-backed processing for files
 * containing {@link GuidanceProcessor#GUIDANCE_TAG_NAME}. It discovers
 * {@link org.machanism.machai.gw.reviewer.Reviewer} implementations using
 * {@link java.util.ServiceLoader}, selects a reviewer by normalized file
 * extension, and delegates extraction while preserving the guidance marker in
 * its original source location. Extracted instructions are sent with the bundled
 * guidance rules. A configured default prompt can also process matching files
 * without an inline marker. Reports contain project-relative file paths and
 * provider messages; {@link GuidanceProcessor#getProcessedFiles()} counts
 * attempts that produced a normalized response.
 * </p>
 *
 * <h2>Acts and episodes</h2>
 * <p>
 * {@link ActProcessor} loads TOML act definitions from built-in
 * {@code /acts/} resources, configured local directories, HTTP or HTTPS
 * locations, or explicit TOML/content files. Acts can inherit using
 * {@code basedOn}; {@code ${super.value}} inserts inherited values into child
 * properties. {@code default.*} properties provide fallbacks, and
 * {@code public.prompt} makes the command prompt available to act templates. A
 * leading {@code >} expands an ad-hoc command into the configured default task
 * act (normally {@code task}). Commands can select episodes, for example
 * {@code review#1,3!} selects episodes 1 and 3 and disables continuation in
 * normal order. Episode YAML front matter may set {@code enabledTools: auto} to
 * request provider-assisted tool selection; an {@code auto} mapping can provide
 * a query to guide selection. Chosen tools are cached per act episode. Outputs
 * and merged properties are exposed through {@link ActProcessor#getResults()}
 * and {@link ActProcessor#getActProperties()}.
 * </p>
 * <p>
 * {@link Episodes} owns an act's ordered prompts. It supports regular execution,
 * explicitly selected 1-based episode IDs, callback-driven repetition, numeric
 * jumps, and jumps to first-level Markdown heading names. It validates selected
 * IDs, records callback results through its owning act processor, and provides
 * episode names and current-episode metadata through
 * {@link Episodes#getActInformation(int)}. A jump to an unknown heading raises
 * {@link EpisodeNotFoundException}.
 * </p>
 *
 * <h2>Command-line entry point and shared metadata</h2>
 * <p>
 * {@link Ghostwriter} parses command-line options and configuration properties,
 * applies command-line precedence, and selects guidance mode by default or act
 * mode with {@code --act}. It configures project, model, instruction, exclusion,
 * thread, and scan-path settings; supports continued multi-line console input;
 * and maps processing outcomes to exit codes. {@link GWConstants} centralizes
 * configuration keys and formatting values. {@link ProjectContextKey} names the
 * operating-system, project identity, layout, source, test, documentation, and
 * module values stored for project-context tools. {@link LoggingConfig} can
 * apply SimpleLogger settings from a classpath properties resource.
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
 * acts.process(projectLayout);
 * }</pre>
 *
 * @see AbstractFileProcessor
 * @see AIFileProcessor
 * @see GuidanceProcessor
 * @see ActProcessor
 * @see Episodes
 */
package org.machanism.machai.gw.processor;
