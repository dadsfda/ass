package com.example.assistant.tools;

import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import com.vladsch.flexmark.html.HtmlRenderer;
import com.vladsch.flexmark.parser.Parser;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Entities;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

@Component
public class PdfGenerateTools {

    private static final DateTimeFormatter FILE_NAME_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    private static final List<Path> DEFAULT_CJK_FONT_CANDIDATES = List.of(
            Paths.get("src", "main", "resources", "fonts", "NotoSansSC-Regular.ttf"),
            Paths.get("src", "main", "resources", "fonts", "NotoSansSC-VF.ttf"),
            Paths.get("C:", "Windows", "Fonts", "NotoSansSC-VF.ttf"),
            Paths.get("C:", "Windows", "Fonts", "NotoSerifSC-VF.ttf"),
            Paths.get("C:", "Windows", "Fonts", "simhei.ttf"),
            Paths.get("C:", "Windows", "Fonts", "simsunb.ttf"),
            Paths.get("C:", "Windows", "Fonts", "Deng.ttf")
    );
    private static final String PDF_BODY_FONT_STACK = "\"Noto Sans SC\", \"Microsoft YaHei\", SimHei, SimSun, serif";

    private final Path outputDirectory;
    private final PdfWriter pdfWriter;
    private final Parser markdownParser;
    private final HtmlRenderer htmlRenderer;

    @Autowired
    public PdfGenerateTools() {
        this(Paths.get("generated", "pdfs"), defaultPdfWriter());
    }

    public PdfGenerateTools(Path outputDirectory, PdfWriter pdfWriter) {
        this.outputDirectory = outputDirectory;
        this.pdfWriter = pdfWriter;
        this.markdownParser = Parser.builder().build();
        this.htmlRenderer = HtmlRenderer.builder().build();
    }

    @Tool(description = "根据文本或 Markdown 内容生成 PDF 文件，并返回保存路径。")
    public String generatePdf(String content, String fileName, Boolean markdown) {
        if (content == null || content.isBlank()) {
            throw new IllegalArgumentException("PDF 内容不能为空");
        }

        try {
            Files.createDirectories(outputDirectory);
            Path outputPath = outputDirectory.resolve(resolveFileName(fileName, content.trim()));
            String html = buildHtmlDocument(content.trim(), Boolean.TRUE.equals(markdown));
            Path writtenPath = pdfWriter.write(html, outputPath);
            return writtenPath.toAbsolutePath().normalize().toString();
        } catch (IOException exception) {
            throw new IllegalStateException("生成 PDF 失败: " + exception.getMessage(), exception);
        }
    }

    private String resolveFileName(String fileName, String content) {
        String timestamp = FILE_NAME_TIME_FORMAT.format(LocalDateTime.now());
        String baseName = (fileName == null || fileName.isBlank())
                ? sanitizeFileName(extractLeadingText(content, 10))
                : sanitizeFileName(fileName.trim());
        if (baseName.isBlank()) {
            baseName = "document";
        }
        return baseName + "-" + timestamp + ".pdf";
    }

    private String sanitizeFileName(String fileName) {
        return fileName
                .replaceAll("[\\\\/:*?\"<>|\\r\\n\\t]+", "-")
                .replaceAll("\\s+", "")
                .replaceAll("-{2,}", "-")
                .replaceAll("^-|-$", "");
    }

    private String extractLeadingText(String content, int maxChars) {
        String normalized = content.replaceAll("\\s+", "");
        if (normalized.length() <= maxChars) {
            return normalized;
        }
        return normalized.substring(0, maxChars);
    }

    private String buildHtmlDocument(String content, boolean markdown) {
        String body = markdown
                ? htmlRenderer.render(markdownParser.parse(content))
                : "<p>" + escapeHtml(content).replace("\n", "<br />") + "</p>";

        Document document = Jsoup.parse("""
                <!DOCTYPE html>
                <html lang="zh-CN">
                <head>
                  <meta charset="UTF-8" />
                  <style>
                    body { font-family: %s; font-size: 12pt; line-height: 1.6; padding: 24px; }
                    h1, h2, h3 { margin-top: 1.2em; }
                    pre { background: #f5f5f5; padding: 12px; white-space: pre-wrap; }
                    code { font-family: Consolas, monospace; }
                    table { border-collapse: collapse; width: 100%%; }
                    th, td { border: 1px solid #d9d9d9; padding: 8px; text-align: left; }
                  </style>
                </head>
                <body></body>
                </html>
                """.formatted(PDF_BODY_FONT_STACK));

        document.outputSettings()
                .syntax(Document.OutputSettings.Syntax.xml)
                .escapeMode(Entities.EscapeMode.xhtml)
                .charset(StandardCharsets.UTF_8)
                .prettyPrint(false);
        document.body().html(body);
        return document.outerHtml();
    }

    private String escapeHtml(String content) {
        return content
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    private static PdfWriter defaultPdfWriter() {
        return (html, outputPath) -> {
            try (OutputStream outputStream = Files.newOutputStream(outputPath)) {
                PdfRendererBuilder builder = new PdfRendererBuilder();
                builder.useFastMode();
                registerCjkFonts(builder);
                builder.withHtmlContent(html, outputPath.getParent().toUri().toString());
                builder.toStream(outputStream);
                builder.run();
                return outputPath;
            } catch (Exception exception) {
                throw new IOException("PDF 渲染失败", exception);
            }
        };
    }

    static List<Path> findAvailableFonts(List<Path> candidates) {
        return candidates.stream().filter(Files::exists).toList();
    }

    private static void registerCjkFonts(PdfRendererBuilder builder) {
        for (Path fontPath : findAvailableFonts(DEFAULT_CJK_FONT_CANDIDATES)) {
            try {
                builder.useFont(fontPath.toFile(), guessFontFamily(fontPath));
            } catch (Exception ignored) {
            }
        }
    }

    private static String guessFontFamily(Path fontPath) {
        String fileName = fontPath.getFileName().toString().toLowerCase();
        if (fileName.contains("noto")) {
            return "Noto Sans SC";
        }
        if (fileName.contains("deng")) {
            return "DengXian";
        }
        if (fileName.contains("hei")) {
            return "SimHei";
        }
        return "SimSun";
    }

    @FunctionalInterface
    public interface PdfWriter {
        Path write(String html, Path outputPath) throws IOException;
    }
}
