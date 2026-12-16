package com.yoohyeok.pagecheck.convert;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * MS Office 문서 → PDF. LibreOffice 를 headless 로 한 번 띄워 바꾼다.
 *
 * 프로필(UserInstallation)을 작업 폴더에 따로 둔다 — 같은 프로필로 두 프로세스가 동시에 뜨면 뒤엣것이
 * 먼저 뜬 프로세스에 일을 넘기고 바로 끝나 결과가 엇갈린다.
 */
@Component
public class LibreOfficePdfConverter implements PdfConverter {

    private static final Set<String> EXTENSIONS = Set.of("doc", "docx", "xls", "xlsx", "ppt", "pptx");

    private final String sofficePath;
    private final Duration timeout;

    public LibreOfficePdfConverter(
            @Value("${checker.convert.soffice-path:soffice}") String sofficePath,
            @Value("${checker.convert.timeout-seconds:120}") long timeoutSeconds) {
        this.sofficePath = sofficePath;
        this.timeout = Duration.ofSeconds(timeoutSeconds);
    }

    @Override
    public Set<String> extensions() {
        return EXTENSIONS;
    }

    @Override
    public Path convert(Path source, Path workDir) {
        Path outDir = workDir.resolve("out");
        Path profile = workDir.resolve("profile");
        ConvertCommand.run(
                List.of(sofficePath,
                        "-env:UserInstallation=" + profile.toUri(),
                        "--headless", "--norestore",
                        "--convert-to", "pdf",
                        "--outdir", outDir.toString(),
                        source.toString()),
                Map.of("HOME", workDir.toString()),
                workDir, timeout);
        String name = source.getFileName().toString();
        Path pdf = outDir.resolve(name.substring(0, name.lastIndexOf('.')) + ".pdf");
        // soffice 는 못 읽는 문서여도 0 으로 끝날 수 있다 — 결과 파일로 판정한다
        if (!Files.isRegularFile(pdf)) {
            throw new PdfConvertException("LibreOffice 가 PDF 를 만들지 못했습니다: "
                    + ConvertCommand.tail(workDir.resolve("convert.log")));
        }
        return pdf;
    }
}
