/*@guidance:
 * >>> ${guidances}/package-info-javadoc.md
 */

/**
 * Provides format-specific adapters that recognize guidance in project files
 * and turn matching files into prompt fragments for the Ghostwriter pipeline.
 *
 * <p>{@link Reviewer} is the package's service-provider interface (SPI). Each
 * implementation advertises file extensions for caller-side dispatch and
 * implements {@link Reviewer#perform(java.io.File, java.io.File)} to apply its
 * format-specific recognition rules and construct a prompt fragment. The
 * extension list is a dispatch aid, not a guarantee that a particular file
 * contains guidance. Reviewers do not discover files, traverse directories,
 * register providers, or submit prompts; those tasks belong to the application
 * that uses the SPI.
 *
 * <p>Reviewers read file content as UTF-8 and use the supplied project root to
 * provide relative path context where their prompt template requires it.
 * Recognition is implemented by each adapter's format-specific text matching;
 * it is not a general project-wide parser. No-match results are generally
 * {@code null}. Read failures are reported as {@link java.io.IOException}, and
 * {@link JavaReviewer} rejects malformed UTF-8 with
 * {@link IllegalArgumentException}. Prompt wording and argument placement are
 * controlled by localized message templates in the {@code document-prompts}
 * resource bundle, so consumers should treat returned fragments as opaque.
 *
 * <p>The built-in adapters support these formats and provide the following
 * context to their templates:
 * <ul>
 * <li>{@link JavaReviewer} supports {@code java} files and detects the
 *     {@code @guidance} tag in Java line or block comments. For ordinary Java
 *     files it supplies the file name, project-relative path, and complete
 *     source; for {@code package-info.java} it supplies the relative path.</li>
 * <li>{@link HtmlReviewer} supports {@code html}, {@code htm}, and {@code xml}
 *     files. It recognizes an HTML/XML comment beginning with the guidance
 *     tag and supplies the file name, project-relative path, and complete
 *     source.</li>
 * <li>{@link MarkdownReviewer} supports {@code md} files, recognizes the tag
 *     in an HTML comment, and supplies the project-relative path and complete
 *     document.</li>
 * <li>{@link PythonReviewer} supports {@code py} files. It extracts non-blank
 *     guidance text from a line comment or a triple-quoted string and supplies
 *     the file name, project-relative path, and extracted text.</li>
 * <li>{@link BasicReviewer} supports VBA {@code bas}, {@code cls}, and
 *     {@code frm} files. It extracts non-blank text following the tag in a VBA
 *     line comment and supplies the file name, project-relative path, and
 *     extracted text.</li>
 * <li>{@link TypeScriptReviewer} supports {@code ts} files. It extracts
 *     non-blank text following the tag in a line or block comment and supplies
 *     the file name, project-relative path, and extracted text.</li>
 * <li>{@link PumlReviewer} supports {@code puml} files. If the tag occurs in
 *     the document, it supplies the project-relative path and complete
 *     document.</li>
 * <li>{@link TextReviewer} advertises {@code txt} and processes files named
 *     {@code @guidance.txt}. It supplies the containing directory's
 *     project-relative path and the complete text.</li>
 * </ul>
 *
 * <p>A caller selects a reviewer, passes the project root and candidate file,
 * and sends a non-{@code null} result to its own prompt consumer:
 *
 * <pre>
 * File projectDirectory = new File(".");
 * File sourceFile = new File(projectDirectory, "src/main/java/Example.java");
 * Reviewer reviewer = new JavaReviewer();
 * String prompt = reviewer.perform(projectDirectory, sourceFile);
 * if (prompt != null) {
 *     promptPipeline.accept(prompt);
 * }
 * </pre>
 *
 * <p>In this example, {@code promptPipeline} is application-owned. Additional
 * {@link Reviewer} implementations can support other formats without changing
 * the SPI; they should document their detection rules, extensions, template
 * inputs, and no-guidance behavior.
 */
package org.machanism.machai.gw.reviewer;
