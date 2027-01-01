/*@guidance:
 * >>> ${guidances}/package-info-javadoc.md
 */

/**
 * Provides format-specific {@link Reviewer} implementations that recognize
 * guidance in project files and create localized prompt fragments for the
 * Ghostwriter pipeline.
 *
 * <p>{@code Reviewer} is the package's service-provider interface. Its
 * implementations advertise supported file extensions, without leading dots,
 * through {@link Reviewer#getSupportedFileExtensions()} so the application can
 * dispatch candidate files to an appropriate reviewer. They implement
 * {@link Reviewer#perform(java.io.File, java.io.File)} to apply
 * format-specific text matching and construct a localized prompt fragment.
 * An advertised extension is only a dispatch aid; it does not guarantee that
 * a file contains guidance. Reviewers do not discover files, traverse
 * directories, register providers, or submit prompts; those responsibilities
 * belong to the application using the SPI.
 *
 * <p>The built-in reviewers read file content as UTF-8. Most use the standard
 * UTF-8 string conversion; {@link JavaReviewer} rejects malformed or
 * unmappable input by throwing {@link IllegalArgumentException}. Read and
 * project-relative path failures may be reported as {@link java.io.IOException}.
 * Recognition is performed by each implementation's format-specific text
 * matching, not by a language parser or a general project-wide parser. These
 * checks establish whether and how a candidate is processed; they do not
 * validate the surrounding file's syntax. Most reviewers return {@code null}
 * when no matching guidance is found. {@link TextReviewer} instead returns
 * the original content of a blank {@code @guidance.txt} file. Localized message
 * templates in the {@code document-prompts} resource bundle determine prompt
 * wording and argument placement, so callers should treat returned fragments
 * as opaque.
 *
 * <p>The built-in implementations support the following formats and supply
 * these values to their localized prompt templates:
 * <ul>
 * <li>{@link JavaReviewer} supports {@code java} files and searches Java line
 *     and block comment text for the {@code @guidance} tag. For ordinary Java
 *     files it supplies the file name, project-relative path, and complete
 *     source; for {@code package-info.java} it supplies the relative path.</li>
 * <li>{@link HtmlReviewer} supports {@code html}, {@code htm}, and {@code xml}
 *     files. It recognizes an HTML/XML comment beginning with the guidance tag
 *     and supplies the file name, project-relative path, and complete source.</li>
 * <li>{@link MarkdownReviewer} supports {@code md} files, recognizes the tag
 *     inside an HTML comment, and supplies the project-relative path and
 *     complete document.</li>
 * <li>{@link PythonReviewer} supports {@code py} files. It extracts non-blank
 *     guidance text from a line comment or a triple-quoted string and supplies
 *     the file name, project-relative path, and extracted text.</li>
 * <li>{@link BasicReviewer} supports VBA {@code bas}, {@code cls}, and
 *     {@code frm} files. It extracts non-blank text following the tag in an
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
 *     project-relative path and the complete text; blank content is returned
 *     unchanged rather than wrapped in the localized template.</li>
 * </ul>
 *
 * <p>A caller selects a reviewer, passes the project root and candidate file,
 * and forwards a non-{@code null} result to its own prompt consumer. For
 * example:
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
 * <p>{@code promptPipeline} is application-owned. Additional
 * {@link Reviewer} implementations can support other formats without changing
 * the SPI; implementations should document their detection rules, supported
 * extensions, template inputs, and behavior when no guidance is found.
 */
package org.machanism.machai.gw.reviewer;
