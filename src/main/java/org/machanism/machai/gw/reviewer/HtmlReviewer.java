package org.machanism.machai.gw.reviewer;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.MessageFormat;
import java.util.ResourceBundle;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.machanism.machai.gw.processor.GuidanceProcessor;
import org.machanism.machai.projectlayout.ProjectLayout;

/*@guidance: >>> ${guidances}/def-class-javadoc.md  */
/**
 * A {@link Reviewer} implementation for HTML and XML files with the
 * {@code .html}, {@code .htm}, or {@code .xml} extension. It identifies
 * guidance comments and turns matching files into localized review prompts.
 *
 * <p>The reviewer reads the complete file as UTF-8 text and looks for the
 * configured guidance tag inside an HTML/XML comment. When guidance is found,
 * it creates a localized prompt containing the file name, its path relative to
 * the project directory, and the complete file content.
 *
 * <p>Guidance is expected to appear in an HTML/XML comment block, for example
 * {@code <!-- @guidance ... -->}. Files without such a comment are not
 * reviewable by this implementation. The source is decoded as UTF-8 and is
 * passed to the prompt template without altering its content.
 *
 * <p>The reviewer uses the first matching guidance comment only as the
 * reviewability test; it does not include the extracted comment separately
 * because the complete source is already supplied to the prompt template.
 */
public class HtmlReviewer implements Reviewer {

	/**
	 * The resource bundle used to obtain localized prompt templates for HTML and
	 * XML files.
	 *
	 * <p>The {@code html_file} resource is expected to accept the file name,
	 * project-relative path, and complete file content, in that order. The bundle
	 * is resolved using the default locale when this reviewer is initialized.
	 *
	 * <p>This field is initialized when an {@code HtmlReviewer} instance is
	 * created and remains unchanged for the lifetime of that instance.
	 */
	private final ResourceBundle promptBundle = ResourceBundle.getBundle("document-prompts");

	/**
	 * Returns the file extensions supported by this reviewer. The returned
	 * extensions do not include a leading period.
	 *
	 * @return an array containing {@code "html"}, {@code "htm"}, and {@code "xml"}
	 */
	@Override
	public String[] getSupportedFileExtensions() {
		return new String[] { "html", "htm", "xml" };
	}

	/**
	 * Reviews the given file and returns a formatted prompt fragment when the
	 * file contains the configured guidance tag in an HTML/XML comment. The
	 * complete file is decoded as UTF-8, and its decoded content is included in
	 * the prompt without additional normalization. The first matching guidance
	 * comment determines whether the file is reviewable; the extracted comment
	 * text is used only for that determination because the prompt contains the
	 * complete source file.
	 *
	 * @param projectDir    the project root directory used to compute a
	 *                      project-relative path for context
	 * @param guidancesFile the HTML/XML file to analyze
	 * @return a formatted prompt fragment, or {@code null} when the file does not
	 *         contain guidance
	 * @throws IOException if an error occurs while reading the file
	 */
	@Override
	public String perform(File projectDir, File guidancesFile) throws IOException {
		String content = new String(Files.readAllBytes(guidancesFile.toPath()), StandardCharsets.UTF_8);

		Pattern pattern = Pattern.compile(
				"<!--\\s*" + GuidanceProcessor.GUIDANCE_TAG_NAME + "\\s*(.*?)\\s*-->",
				Pattern.DOTALL);
		Matcher matcher = pattern.matcher(content);

		if (!matcher.find()) {
			return null;
		}

		return MessageFormat.format(
				promptBundle.getString("html_file"),
				guidancesFile.getName(),
				ProjectLayout.getRelativePath(projectDir, guidancesFile),
				content);
	}

}
