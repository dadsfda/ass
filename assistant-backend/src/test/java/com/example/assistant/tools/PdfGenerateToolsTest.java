package com.example.assistant.tools;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class PdfGenerateToolsTest {

    @TempDir
    Path tempDir;

    @Test
    void shouldNormalizeMarkdownHtmlToXhtmlBeforeRendering() throws Exception {
        AtomicReference<String> capturedHtml = new AtomicReference<>();
        PdfGenerateTools tools = new PdfGenerateTools(tempDir, (html, outputPath) -> {
            capturedHtml.set(html);
            Files.createDirectories(outputPath.getParent());
            Files.writeString(outputPath, "mock-pdf");
            return outputPath;
        });

        String path = tools.generatePdf("第一行<br>第二行", "xhtml-check", true);

        assertThat(path).contains("xhtml-check");
        assertThat(capturedHtml.get()).contains("<br />");
        assertThat(capturedHtml.get()).doesNotContain("<br>");
    }

    @Test
    void shouldCreatePdfFilePathForPlainTextContent() throws Exception {
        PdfGenerateTools tools = new PdfGenerateTools(tempDir, (html, outputPath) -> {
            Files.createDirectories(outputPath.getParent());
            Files.writeString(outputPath, html);
            return outputPath;
        });

        String path = tools.generatePdf("这是一个测试文档", "plain-text-report", false);
        Path writtenFile = Path.of(path);

        assertThat(Files.exists(writtenFile)).isTrue();
        assertThat(writtenFile.getFileName().toString()).startsWith("plain-text-report-");
        assertThat(Files.readString(writtenFile)).contains("这是一个测试文档");
    }
}
