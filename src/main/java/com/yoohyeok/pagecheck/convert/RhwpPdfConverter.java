package com.yoohyeok.pagecheck.convert;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** 한글 문서(hwp·hwpx) → PDF. rhwp CLI({@code rhwp export-pdf}) 로 바꾼다 */
@Component
public class RhwpPdfConverter implements PdfConverter {

    private static final Set<String> EXTENSIONS = Set.of("hwp", "hwpx");

    private final String rhwpPath;
    private final Duration timeout;

    public RhwpPdfConverter(
            @Value("${checker.convert.rhwp-path:rhwp}") String rhwpPath,
            @Value("${checker.convert.timeout-seconds:120}") long timeoutSeconds) {
        this.rhwpPath = rhwpPath;
        this.timeout = Duration.ofSeconds(timeoutSeconds);
    }

    @Override
    public Set<String> extensions() {
        return EXTENSIONS;
    }

    @Override
    public Path convert(Path source, Path workDir) {
        Path pdf = workDir.resolve("out.pdf");
        ConvertCommand.run(
                List.of(rhwpPath, "export-pdf", source.toString(), "-o", pdf.toString()),
                Map.of(), // HOME 을 바꾸지 않는다 — rhwp 가 홈 아래에 글꼴 색인을 캐시해 두 번째부터 빨라진다
                workDir, timeout);
        if (!Files.isRegularFile(pdf)) {
            throw new PdfConvertException("rhwp 가 PDF 를 만들지 못했습니다: "
                    + ConvertCommand.tail(workDir.resolve("convert.log")));
        }
        return pdf;
    }
}
