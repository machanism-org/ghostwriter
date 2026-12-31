/*@guidance:
 * >>> ${guidances}/package-info-javadoc.md
 */

/**
 * Provides format-specific adapters that recognize guidance in project files
 * and convert matching files into prompt fragments for the Ghostwriter
 * pipeline.
 *
 * <p>{@link Reviewer} is the package's service-provider interface (SPI).
 * Implementations advertise file extensions for caller-side dispatch and
 * implement {@link Reviewer#perform(java.io.File, java.io.File)} to apply their
 * format-specific recognition rules and construct a prompt fragment. An
 * advertised extension is only a dispatch aid; it does not guarantee that a
 * file contains guidance. Reviewers do not discover files, traverse
 * directories, register providers, or submit prompts. Those responsibilities
 * belong to the application that uses the SPI.
 *
 * <p>Reviewers read file content as UTF-8. Most adapters decode using the
 * standard UTF-8 string conversion; {@link JavaReviewer} rejects malformed or
 * unmappable UTF-8 by throwing {@link IllegalArgumentException}. Read and
 * project-relative path failures may be reported as {@link java.io.IOException}.
 * Recognition is performed by each adapter's format-specific text matching,
 * not by a general project-wide parser. No-match results are generally
 * {@code null}; {@link TextReviewer} returns the original content for a blank
 * {@code @guidance.txt} file. Localized message templates in the
 * {@code document-prompts} resource bundle control prompt wording and argument
 * placement, so consumers should treat returned fragments as opaque.
 *
 * <p>The built-in adapters support the following formats and provide the
 * described context to their prompt templates:
 * <ul>
 * <li>{@link JavaReviewer} supports {@code java} files and detects the
 *     {@code @guidance} tag in Java line or block comment text. For ordinary
 *     Java files it supplies the file name, project-relative path, and complete
 *     source; for {@code package-info.java} it supplies the relative path.</li>
 * <li>{@link HtmlReviewer} supports {@code html}, {@code htm}, and {@code xml}
 *     files. It recognizes an HTML/XML comment whose content begins with the
 *     guidance tag and supplies the file name, project-relative path, and
 *     complete source.</li>
 * <li>{@link MarkdownReviewer} supports {@code md} files, recognizes the tag
 *     within an HTML comment, and supplies the project-relative path and
 *     complete document.</li>
 * <li>{@link PythonReviewer} supports {@code py} files. It extracts non-blank
 *     guidance text from a line comment or a triple-quoted string and supplies
 *     the file name, project-relative path, and extracted text.</li>
 * <li>{@link BasicReviewer} supports VBA {@code bas}, {@code cls}, and
 *     {@code frm} files. It extracts non-blank text following the tag in a VBA
 *     apostrophe or {@code Rem} line comment and supplies the file name,
 *     project-relative path, and extracted text.</li>
 * <li>{@link TypeScriptReviewer} supports {@code ts} files. It extracts
 *     non-blank text following the tag in a line or block comment and supplies
 *     the file name, project-relative path, and extracted text.</li>
 * <li>{@link PumlReviewer} supports {@code puml} files. If the tag occurs
 *     anywhere in the document, it supplies the project-relative path and
 *     complete document.</li>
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
