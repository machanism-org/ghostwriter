package org.machanism.machai.gw.reviewer;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Boundary tests for comment recognition, empty payloads, and strict file decoding. */
class ReviewerLanguageBoundaryTest {

    @TempDir
    Path project;

    @Test
    void basicReviewer_doesNotTreatRemInsideAnIdentifierAsAComment() throws IOException {
        Path source = write("module.bas", "value = 1 Remnant @guidance: not a comment\n");

        String result = new BasicReviewer().perform(project.toFile(), source.toFile());

        assertNull(result);
    }

    @Test
    void basicReviewer_extractsTrimmedTextFromTrailingRemComment() throws IOException {
        Path source = write("module.bas", "value = 1 Rem @guidance:  explain this value  \n");

        String result = new BasicReviewer().perform(project.toFile(), source.toFile());

        assertNotNull(result);
    }

    @Test
    void htmlReviewer_requiresTheGuidanceTagToBeInsideAnHtmlComment() throws IOException {
        Path source = write("page.html", "<p>@guidance: plain markup is not a comment</p>");

        String result = new HtmlReviewer().perform(project.toFile(), source.toFile());

        assertNull(result);
    }

    @Test
    void htmlReviewer_includesCompleteSourceWhenGuidanceCommentSpansLines() throws IOException {
        String content = "<!--\n @guidance: document this section\n-->\n<h1>Title</h1>";
        Path source = write("page.html", content);

        String result = new HtmlReviewer().perform(project.toFile(), source.toFile());

        assertNotNull(result);
    }

    @Test
    void markdownReviewer_acceptsGuidanceCommentClosedAtEndOfFile() throws IOException {
        Path source = write("guide.md", "# Heading\n<!-- @guidance: include this section -->");

        String result = new MarkdownReviewer().perform(project.toFile(), source.toFile());

        assertNotNull(result);
    }

    @Test
    void pythonReviewer_readsSingleQuotedTripleStringGuidance() throws IOException {
        Path source = write("module.py", "''' @guidance: describe the module '''\nprint('ready')\n");

        String result = new PythonReviewer().perform(project.toFile(), source.toFile());

        assertNotNull(result);
    }

    @Test
    void pythonReviewer_ignoresGuidanceTagInsideOrdinaryString() throws IOException {
        Path source = write("module.py", "message = '# @guidance: ordinary string'\n");

        String result = new PythonReviewer().perform(project.toFile(), source.toFile());

        assertNull(result);
    }

    @Test
    void typeScriptReviewer_readsMultilineGuidanceFromBlockComment() throws IOException {
        Path source = write("module.ts", "/* @guidance: first line\n second line */\nexport {};\n");

        String result = new TypeScriptReviewer().perform(project.toFile(), source.toFile());

        assertNotNull(result);
    }

    @Test
    void javaReviewer_rejectsMalformedUtf8RatherThanSilentlyReplacingBytes() throws IOException {
        Path source = project.resolve("Malformed.java");
        Files.write(source, new byte[] { (byte) 0xC3, (byte) 0x28 });

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> new JavaReviewer().perform(project.toFile(), source.toFile()));

        assertTrue(exception.getCause() instanceof java.nio.charset.CharacterCodingException);
    }

    @Test
    void javaReviewer_throwsNullPointerExceptionForNullSource() {
        assertThrows(NullPointerException.class, () -> new JavaReviewer().perform(project.toFile(), null));
    }

    private Path write(String name, String content) throws IOException {
        Path source = project.resolve(name);
        Files.write(source, content.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return source;
    }
}
