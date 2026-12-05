package org.machanism.machai.gw.reviewer;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class BasicReviewerTest {

    @TempDir
    Path projectDir;

    @Test
    void getSupportedFileExtensions_returnsVbaExtensions() {
        // Arrange
        BasicReviewer reviewer = new BasicReviewer();

        // Act
        String[] extensions = reviewer.getSupportedFileExtensions();

        // Assert
        assertArrayEquals(new String[] { "bas", "cls", "frm" }, extensions);
    }

    @ParameterizedTest
    @MethodSource("vbaGuidanceComments")
    void perform_formatsLineAndTrailingGuidanceComments(String source, String expectedPath) throws IOException {
        // Arrange
        BasicReviewer reviewer = new BasicReviewer();
        Path file = write("Module.bas", source);

        // Act
        String prompt = reviewer.perform(projectDir.toFile(), file.toFile());

        // Assert
        assertTrue(prompt.contains("Module.bas"));
        assertTrue(prompt.contains(expectedPath));
    }

    @Test
    void perform_ignoresGuidanceTextWhenItIsNotAComment() throws IOException {
        // Arrange
        BasicReviewer reviewer = new BasicReviewer();
        Path file = write("Module.bas", "value = \"' @guidance: string text\"\nvalue = 1\n");

        // Act
        String prompt = reviewer.perform(projectDir.toFile(), file.toFile());

        // Assert
        assertNull(prompt);
    }

    @ParameterizedTest
    @MethodSource("emptyOrAbsentGuidance")
    void perform_returnsNullWhenGuidanceIsAbsentOrBlank(String source) throws IOException {
        // Arrange
        BasicReviewer reviewer = new BasicReviewer();
        Path file = write("Module.bas", source);

        // Act
        String prompt = reviewer.perform(projectDir.toFile(), file.toFile());

        // Assert
        assertNull(prompt);
    }

    @Test
    void perform_propagatesReadFailure() {
        // Arrange
        BasicReviewer reviewer = new BasicReviewer();
        Path missingFile = projectDir.resolve("missing.bas");

        // Act and Assert
        assertThrows(IOException.class, () -> reviewer.perform(projectDir.toFile(), missingFile.toFile()));
    }

    private Path write(String name, String content) throws IOException {
        Path file = projectDir.resolve(name);
        Files.write(file, content.getBytes(StandardCharsets.UTF_8));
        return file;
    }

    private static Stream<org.junit.jupiter.params.provider.Arguments> vbaGuidanceComments() {
        return Stream.of(
                org.junit.jupiter.params.provider.Arguments.of("' @guidance: document this\n", "Module.bas"),
                org.junit.jupiter.params.provider.Arguments.of("Rem @guidance: explain module\n", "Module.bas"),
                org.junit.jupiter.params.provider.Arguments.of("value = 1 ' @guidance: explain assignment\n", "Module.bas"),
                org.junit.jupiter.params.provider.Arguments.of("value = \"text\" ' @guidance: explain value\n", "Module.bas"));
    }

    private static Stream<String> emptyOrAbsentGuidance() {
        return Stream.of(
                "value = 1\n",
                "' @guidance\n",
                "Rem @guidance:   \n",
                "value = \"@guidance: not comment\"\n");
    }
}
