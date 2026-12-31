package org.machanism.machai.gw.processor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.File;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.machanism.macha.core.commons.configurator.PropertiesConfigurator;
import org.machanism.machai.gw.reviewer.Reviewer;
import org.machanism.machai.gw.tools.ProcessTerminationException;
import org.machanism.machai.process.tools.EndTaskException;
import org.machanism.machai.projectlayout.ProjectLayout;

/** Additional package-only edge and output-format coverage. */
class ProcessorPackageCoverageExpansionTest {

    @TempDir
    Path tempDir;

    @Test
    void prettyPrintIfJson_preservesPlainMalformedAndNullResponses() {
        assertNull(AIFileProcessor.prettyPrintIfJson(null));
        assertEquals(" plain text ", AIFileProcessor.prettyPrintIfJson(" plain text "));
        assertEquals("{broken}", AIFileProcessor.prettyPrintIfJson("{broken}"));
        assertEquals("not json", AIFileProcessor.prettyPrintIfJson("not json"));
    }

    @Test
    void prettyPrintIfJson_indentsJsonAndFormatsNestedCommandReport() {
        String formattedObject = AIFileProcessor.prettyPrintIfJson("{\"name\":\"Ada\",\"active\":true}");
        assertTrue(formattedObject.contains("\n"));
        assertTrue(formattedObject.contains("\"name\""));

        String response = "{\"exitCode\":2,\"message\":\"first\\nsecond\",\"logReport\":{\"output\":[\"line\",null,{\"detail\":\"two\"}]}}";
        String formattedResult = AIFileProcessor.prettyPrintIfJson(response);
        assertTrue(formattedResult.startsWith("Command result:"));
        assertTrue(formattedResult.contains("Exit code: 2"));
        assertTrue(formattedResult.contains("Message:"));
        assertTrue(formattedResult.contains("-"));
        assertTrue(formattedResult.contains("Log report:"));
        assertFalse(formattedResult.endsWith("\n"));
    }

    @Test
    void prettyPrintIfJson_doesNotTreatIncompatibleExitCodeObjectsAsCommandResults() {
        String formatted = AIFileProcessor.prettyPrintIfJson("{\"exitCode\":\"wrong\",\"unknown\":true}");
        assertTrue(formatted.contains("\"exitCode\""));
        assertFalse(formatted.startsWith("Command result:"));
        assertTrue(AIFileProcessor.prettyPrintIfJson("[]").startsWith("["));
    }

    @Test
    void guidanceProcessFile_usesExtractedGuidanceAndRecordsBlankResponseAsSuccessfulWork() throws Exception {
        Path source = Files.write(tempDir.resolve("Example.txt"), Collections.singletonList("content"), StandardCharsets.UTF_8);
        TestGuidanceProcessor processor = new TestGuidanceProcessor(tempDir.toFile());
        processor.register("txt", "instructions from reviewer");
        processor.response = "  ";
        ProjectLayout layout = projectLayout(tempDir.toFile());

        processor.processOne(layout, source.toFile());

        assertEquals(1, processor.getProcessedFiles());
        assertEquals(1, processor.getReport().size());
        assertEquals("OK", processor.getReport().get(0).get("message"));
        assertEquals("Example.txt", processor.getReport().get(0).get("file"));
        assertEquals("instructions from reviewer", processor.lastGuidance);
    }

    @Test
    void guidanceProcessFile_usesDefaultPromptForUnreviewedFileAndSkipsNonmatchingFiles() throws Exception {
        Path source = Files.write(tempDir.resolve("README.unknown"), Collections.singletonList("content"), StandardCharsets.UTF_8);
        TestGuidanceProcessor processor = new TestGuidanceProcessor(tempDir.toFile());
        processor.setDefaultPrompt("summarize");
        processor.response = "done";
        ProjectLayout layout = projectLayout(tempDir.toFile());

        processor.processOne(layout, source.toFile());
        assertEquals(1, processor.getProcessedFiles());
        assertEquals("done", processor.getReport().get(0).get("message"));
        assertEquals("summarize", processor.lastGuidance);

        processor.setDefaultPrompt(null);
        processor.setPathMatcher(java.nio.file.FileSystems.getDefault().getPathMatcher("glob:**/*.java"));
        processor.setPath(null);
        processor.processOne(layout, source.toFile());
        assertEquals(1, processor.getProcessedFiles());
    }

    @Test
    void processInfoAndFileDirectoryMetadataHandleInteractiveAndEmptyInputs() {
        AIFileProcessor processor = new AIFileProcessor(tempDir.toFile(), new PropertiesConfigurator(), "model");
        ProjectLayout layout = projectLayout(tempDir.toFile());
        processor.setInteractive(true);
        String info = processor.getProcessInfo(layout, tempDir.resolve("a.txt").toFile());
        assertNotNull(info);
        assertFalse(info.contains("Do not ask any question"));
        assertNull(processor.getDirInfoLine(Collections.emptyList(), tempDir.toFile()));
        assertNull(processor.getDirInfoLine(Arrays.asList("missing", null), tempDir.toFile()));
    }

    @Test
    void ghostwriterTerminationHelperReturnsCodeForBlankAndDescriptiveMessages() throws Exception {
        Method method = Ghostwriter.class.getDeclaredMethod("handleProcessTermination", ProcessTerminationException.class);
        method.setAccessible(true);

        assertEquals(0, method.invoke(null, new ProcessTerminationException(0)));
        assertEquals(7, method.invoke(null, new ProcessTerminationException("stop", 7)));
    }

    @Test
    void actProcessorDefaultActAndExitCommandKeepTheirContracts() throws Exception {
        ActProcessor processor = new ActProcessor(tempDir.toFile(), "model", new PropertiesConfigurator());
        assertEquals("task", processor.getDefaultActName());
        processor.setDefaultActName("custom-task");
        assertEquals("custom-task", processor.getDefaultActName());
        processor.setDefaultActName(null);
        assertNull(processor.getDefaultActName());

        EndTaskException exception = org.junit.jupiter.api.Assertions.assertThrows(EndTaskException.class,
                () -> processor.setAct("."));
        assertNotNull(exception);
    }

    @Test
    void actLocationAndExtensionResolutionCoverEmptyAndDottedNames() throws Exception {
        Method extensionCheck = ActProcessor.class.getDeclaredMethod("isExtentionExists", String.class);
        extensionCheck.setAccessible(true);
        assertEquals(false, extensionCheck.invoke(null, new Object[] { null }));
        assertEquals(false, extensionCheck.invoke(null, ""));
        assertEquals(false, extensionCheck.invoke(null, ".hidden"));
        assertEquals(false, extensionCheck.invoke(null, "file."));
        assertEquals(true, extensionCheck.invoke(null, "folder.with.dots/file.toml"));

        ActProcessor processor = new ActProcessor(tempDir.toFile(), "model", new PropertiesConfigurator());
        processor.setActsLocation("  ");
        assertEquals("acts", getActLocation(processor));
    }

    private static String getActLocation(ActProcessor processor) throws Exception {
        java.lang.reflect.Field field = ActProcessor.class.getDeclaredField("actsLocation");
        field.setAccessible(true);
        return (String) field.get(processor);
    }

    private static ProjectLayout projectLayout(File projectDir) {
        ProjectLayout layout = mock(ProjectLayout.class);
        when(layout.getProjectDir()).thenReturn(projectDir);
        when(layout.getParentId()).thenReturn(null);
        when(layout.getSources()).thenReturn(Collections.emptyList());
        when(layout.getTests()).thenReturn(Collections.emptyList());
        when(layout.getDocuments()).thenReturn(Collections.emptyList());
        when(layout.getModules()).thenReturn(Collections.emptyList());
        when(layout.getProjectName()).thenReturn("sample");
        when(layout.getProjectId()).thenReturn("sample");
        when(layout.getProjectLayoutType()).thenReturn("test");
        return layout;
    }

    private static final class TestGuidanceProcessor extends GuidanceProcessor {
        private String response;
        private String lastGuidance;

        private TestGuidanceProcessor(File rootDir) {
            super(rootDir, "model", new PropertiesConfigurator());
        }

        @Override
        void loadReviewers() {
            // Keep tests independent of runtime ServiceLoader registrations.
        }

        @Override
        protected boolean match(File file, ProjectLayout layout) {
            if (file == null) {
                return false;
            }
            java.nio.file.PathMatcher matcher = getPathMatcher();
            if (matcher != null && getPath() == null) {
                String relativePath = ProjectLayout.getRelativePath(getRootDir(), file);
                return relativePath != null && matcher.matches(new File(relativePath).toPath());
            }
            return true;
        }

        private void register(String extension, String guidance) throws Exception {
            FieldAccessor.putReviewer(this, extension, new Reviewer() {
                @Override
                public String[] getSupportedFileExtensions() {
                    return new String[] { extension };
                }

                @Override
                public String perform(File projectDir, File file) {
                    return guidance;
                }
            });
        }

        private void processOne(ProjectLayout layout, File file) throws IOException {
            processFile(layout, file);
        }

        @Override
        public String process(ProjectLayout layout, File file, String guidance) {
            lastGuidance = guidance;
            return response;
        }

        @Override
        protected String process(ProjectLayout layout, File file, String instructions, String... prompts) {
            lastGuidance = prompts[prompts.length - 1];
            return response;
        }
    }

    private static final class FieldAccessor {
        @SuppressWarnings("unchecked")
        private static void putReviewer(GuidanceProcessor processor, String extension, Reviewer reviewer) throws Exception {
            java.lang.reflect.Field field = GuidanceProcessor.class.getDeclaredField("reviewerMap");
            field.setAccessible(true);
            ((Map<String, Reviewer>) field.get(processor)).put(extension, reviewer);
        }
    }
}
