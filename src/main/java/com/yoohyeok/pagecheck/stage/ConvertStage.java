package com.yoohyeok.pagecheck.stage;

import com.yoohyeok.pagecheck.config.CheckerProperties;
import com.yoohyeok.pagecheck.convert.PdfConvertException;
import com.yoohyeok.pagecheck.convert.PdfConverter;
import com.yoohyeok.pagecheck.support.FileNames;
import com.yoohyeok.pagecheck.support.ListWorkbook;
import com.yoohyeok.pagecheck.support.StageFolders;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 3단계: 고른 파일을 PDF 로 바꾼다. 한글은 rhwp, MS Office 는 LibreOffice 를 쓰고, PDF 는 그대로 복사한다.
 * 문서 한 건의 실패는 목록에 남기고 다음으로 넘어간다.
 */
@Component
public class ConvertStage {

    private static final Logger log = LoggerFactory.getLogger(ConvertStage.class);
    private static final String PDF = "pdf";
    /** 윈도우의 LibreOffice 는 작업 폴더 경로가 길면 오류 없이 빈손으로 끝난다(127자 성공, 170자 실패 확인) */
    private static final int SAFE_PATH_LENGTH = 140;

    private final CheckerProperties properties;
    private final List<PdfConverter> converters;
    private final AtomicInteger nextWorkDir = new AtomicInteger();

    public ConvertStage(CheckerProperties properties, List<PdfConverter> converters) {
        this.properties = properties;
        this.converters = converters;
    }

    private record Result(String extension, String filename, String status, double seconds, String error) {

        boolean failed() {
            return status.equals("실패");
        }
    }

    public void run() throws IOException, InterruptedException {
        Map<String, List<Path>> filtered = StageFolders.filesByExtension(properties.filterDir(), "filter");
        String runId = StageFolders.timestamp();
        Files.createDirectories(properties.pdfDir());
        int pathLength = Files.createDirectories(properties.convertWorkDir()).toString().length();
        if (pathLength > SAFE_PATH_LENGTH) {
            log.warn("작업 폴더 경로가 길어({}자) MS Office 문서 변환이 실패할 수 있습니다. 프로젝트를 더 짧은 경로로 옮기세요", pathLength);
        }

        int threads = Math.max(1, properties.convert().maxConcurrent());
        long started = System.nanoTime();
        List<Future<Result>> futures = new ArrayList<>();
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            for (Map.Entry<String, List<Path>> entry : filtered.entrySet()) {
                String extension = entry.getKey();
                PdfConverter converter = converterFor(extension);
                if (converter == null && !extension.equals(PDF)) {
                    log.warn("변환할 수 없는 형식이라 건너뜁니다: .{} {}개", extension, entry.getValue().size());
                    continue;
                }
                for (Path source : entry.getValue()) {
                    futures.add(pool.submit(() -> convertOne(converter, extension, source, runId)));
                }
            }
            log.info("변환 대상 {}개, 동시에 {}개씩", futures.size(), threads);
        }
        log.info("전체 소요시간 {}초", secondsSince(started));
        writeResults(futures, runId);
    }

    private void writeResults(List<Future<Result>> futures, String runId) throws IOException, InterruptedException {
        List<List<Object>> rows = new ArrayList<>();
        int failed = 0;
        for (Future<Result> future : futures) {
            Result result;
            try {
                result = future.get();
            } catch (ExecutionException e) {
                throw new IllegalStateException(e.getCause());
            }
            rows.add(List.of(result.extension(), result.filename(), result.status(), result.seconds(), result.error()));
            failed += result.failed() ? 1 : 0;
        }
        try (ListWorkbook list = new ListWorkbook()) {
            list.addSheet("변환결과", List.of("확장자", "파일명", "결과", "소요시간(초)", "오류"), rows);
            list.save(properties.pdfDir().resolve("_변환결과_" + runId + ".xlsx"));
        }
        log.info("[3/4 convert] 완료: 대상 {}개, 실패 {}개", rows.size(), failed);
    }

    private Result convertOne(PdfConverter converter, String extension, Path source, String runId) {
        String filename = source.getFileName().toString();
        long started = System.nanoTime();
        try {
            Path target = pdfPath(properties.pdfDir(), extension, source);
            if (!properties.convert().overwrite() && isUpToDate(source, target)) {
                return new Result(extension, filename, "기존 PDF 사용", 0, "");
            }
            boolean alreadyPdf = extension.equals(PDF);
            Path pdf = alreadyPdf ? source : convertInWorkDir(converter, extension, source);
            keepPrevious(target, extension, runId);
            Files.createDirectories(target.getParent());
            Files.copy(pdf, target);
            // 원본의 수정일을 찍어 둔다 — 원본이 다른 파일로 바뀌면 다시 변환할 수 있게
            Files.setLastModifiedTime(target, Files.getLastModifiedTime(source));
            double seconds = secondsSince(started);
            String status = alreadyPdf ? "복사" : "성공";
            log.info("변환 {}: .{} {} ({}초)", status, extension, filename, seconds);
            return new Result(extension, filename, status, seconds, "");
        } catch (PdfConvertException | IOException e) {
            log.warn("변환 실패: .{} {} — {}", extension, filename, e.getMessage());
            return new Result(extension, filename, "실패", secondsSince(started), String.valueOf(e.getMessage()));
        }
    }

    /** 작업 폴더는 지우지 않고 남긴다 — 실패한 문서의 convert.log 를 볼 수 있다. stage3Clean 이 함께 지운다 */
    private Path convertInWorkDir(PdfConverter converter, String extension, Path source) throws IOException {
        Path workDir = createWorkDir();
        Path copy = Files.copy(source, workDir.resolve("source." + extension));
        return converter.convert(copy, workDir);
    }

    /** 2단계 파일에 대응하는 PDF 경로 */
    static Path pdfPath(Path pdfDir, String extension, Path source) {
        return pdfDir.resolve(extension).resolve(FileNames.baseName(source.getFileName().toString()) + ".pdf");
    }

    /** 지금 원본으로 만든 PDF 인지. 파일시스템마다 시각 정밀도가 달라 2초까지는 같다고 본다 */
    static boolean isUpToDate(Path source, Path pdf) throws IOException {
        return Files.isRegularFile(pdf)
                && Math.abs(Files.getLastModifiedTime(source).toMillis() - Files.getLastModifiedTime(pdf).toMillis()) <= 2000;
    }

    /** 경로를 짧게 유지하려고 이름 대신 번호를 쓴다. 비어 있는 다음 번호를 차지할 때까지 올린다 */
    private Path createWorkDir() throws IOException {
        for (int n = nextWorkDir.incrementAndGet(); ; n = nextWorkDir.incrementAndGet()) {
            Path dir = properties.convertWorkDir().resolve(String.valueOf(n));
            if (Files.notExists(dir)) {
                return Files.createDirectory(dir);
            }
        }
    }

    private void keepPrevious(Path target, String extension, String runId) throws IOException {
        if (Files.exists(target)) {
            Path kept = properties.pdfDir().resolve("_이전_" + runId).resolve(extension);
            Files.createDirectories(kept);
            Files.move(target, kept.resolve(target.getFileName()));
        }
    }

    private PdfConverter converterFor(String extension) {
        return converters.stream().filter(c -> c.extensions().contains(extension)).findFirst().orElse(null);
    }

    private static double secondsSince(long started) {
        return Math.round((System.nanoTime() - started) / 100_000_000.0) / 10.0;
    }
}
