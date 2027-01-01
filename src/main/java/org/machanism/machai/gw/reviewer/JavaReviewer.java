package org.machanism.machai.gw.reviewer;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.MessageFormat;
import java.util.ResourceBundle;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.apache.commons.lang3.Strings;
import org.machanism.machai.gw.processor.GuidanceProcessor;
import org.machanism.machai.projectlayout.ProjectLayout;

/*@guidance: >>> ${guidances}/def-class-javadoc.md */
/**
 * {@link Reviewer} implementation for Java source files ({@code .java}).
 *
 * <p>The reviewer reads source files as UTF-8 and detects the presence of the
 * {@link GuidanceProcessor#GUIDANCE_TAG_NAME @guidance} tag in block or line
 * comment text. Detection is text-based rather than a Java-language parse.
 * A matching file is converted into the localized prompt fragment
 * appropriate for its kind of Java source file.
 *
 * <p>When processing {@code package-info.java}, the reviewer emits a
 * package-level prompt fragment containing path context only. For all other
 * Java files, it emits a prompt fragment containing the complete file content.
 */
public class JavaReviewer implements Reviewer {

	/**
	 * Localized prompt templates used to construct review requests for Java
	 * source files.
	 *
	 * <p>The bundle is loaded using the default locale and must provide the
	 * {@code java_file} and {@code java_package_info_file} message keys.
	 * The field is initialized when a reviewer instance is created, so a
	 * missing bundle prevents construction of the reviewer. If either required
	 * message key is absent, processing a matching file fails with a
	 * {@link java.util.MissingResourceException}.
	 */
	private final ResourceBundle promptBundle = ResourceBundle.getBundle("document-prompts");

	/**
	 * Returns the file extensions supported by this reviewer.
	 *
	 * @return a new array containing the supported {@code "java"} extension
	 */
	@Override
	public String[] getSupportedFileExtensions() {
		return new String[] { "java" };
	}

	/**
	 * Reviews the provided Java file and, if guidance is present, returns a
	 * formatted prompt fragment.
	 *
	 * <p>The file is decoded as UTF-8 with malformed and unmappable byte
	 * sequences rejected. Matching is based on the presence of the guidance
	 * tag in comment text. The complete source is included in the prompt for
	 * ordinary Java files, while {@code package-info.java} receives the
	 * package-level prompt containing its relative path. Only the first
	 * matching guidance comment is required to produce a result.
	 *
	 * @param projectDir    the project root directory used to compute a
	 *                      project-relative path for context
	 * @param guidancesFile the Java file to analyze
	 * @return a formatted prompt fragment, or {@code null} when the file does
	 *         not contain a matching guidance comment
	 * @throws IOException if an error occurs while reading the file or
	 *                     resolving its project-relative path
	 * @throws IllegalArgumentException if the file contains bytes that are not
	 *                                  valid UTF-8
	 * @throws NullPointerException if either argument is {@code null}
	 * @throws java.util.MissingResourceException if the prompt bundle does not
	 *         contain the message key required for the matching file
	 */
	@Override
	public String perform(File projectDir, File guidancesFile) throws IOException {
		String result = null;
		try {
			String content = StandardCharsets.UTF_8.newDecoder()
					.onMalformedInput(CodingErrorAction.REPORT)
					.onUnmappableCharacter(CodingErrorAction.REPORT)
					.decode(ByteBuffer.wrap(Files.readAllBytes(guidancesFile.toPath())))
					.toString();

			if (Strings.CS.contains(content, GuidanceProcessor.GUIDANCE_TAG_NAME)) {
				Pattern pattern = Pattern.compile(
						"(?:/\\*.*?" + GuidanceProcessor.GUIDANCE_TAG_NAME + "\\s*(.*?)\\s*\\*/)|"
								+ "(?://\\s*" + GuidanceProcessor.GUIDANCE_TAG_NAME + "\\s*(.*))",
						Pattern.DOTALL);
				Matcher matcher = pattern.matcher(content);
				if (matcher.find()) {
					if (Strings.CS.equals(guidancesFile.getName(), "package-info.java")) {
						String relatedFilePath = ProjectLayout.getRelativePath(projectDir, guidancesFile);
						result = MessageFormat.format(promptBundle.getString("java_package_info_file"), relatedFilePath);
					} else {
						String relativePath = ProjectLayout.getRelativePath(projectDir, guidancesFile);
						String name = guidancesFile.getName();
						result = MessageFormat.format(promptBundle.getString("java_file"), name, relativePath, content);
					}
				}
			}
		} catch (CharacterCodingException e) {
			throw new IllegalArgumentException("File: " + guidancesFile.getAbsolutePath(), e);
		}
		return result;
	}

	/**
	 * Extracts the declared package name from a Java source snippet.
	 *
	 * <p>The first declaration matching the method's package-declaration pattern
	 * is returned. This is a lightweight text search and does not attempt to
	 * parse comments or string literals.
	 *
	 * @param content the full text content of a Java source file
	 * @return the declared package name, or {@code "<default package>"} when no
	 *         package declaration is present
	 * @throws NullPointerException if {@code content} is {@code null}
	 */
	public static String extractPackageName(String content) {
		Pattern pattern = Pattern.compile("\\bpackage\\s+([a-zA-Z_][\\w\\.]*);");
		Matcher matcher = pattern.matcher(content);
		if (matcher.find()) {
			return matcher.group(1);
		}
		return "<default package>";
	}
}
