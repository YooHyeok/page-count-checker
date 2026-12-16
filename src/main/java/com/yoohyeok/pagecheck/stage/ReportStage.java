package com.yoohyeok.pagecheck.stage;

import com.yoohyeok.pagecheck.StageException;
import com.yoohyeok.pagecheck.config.CheckerProperties;
import com.yoohyeok.pagecheck.report.PageCountRow;
import com.yoohyeok.pagecheck.report.PageCountWorkbook;
import com.yoohyeok.pagecheck.support.FileNames;
import com.yoohyeok.pagecheck.support.StageFolders;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** 4단계: PDF 쪽수를 세어 검증 엑셀을 만든다. 손으로 적은 원본 페이지수를 덮지 않게 실행마다 새 파일로 쓴다 */
@Component
public class ReportStage {

    private static final Logger log = LoggerFactory.getLogger(ReportStage.class);

    private final CheckerProperties properties;

    public ReportStage(CheckerProperties properties) {
        this.properties = properties;
    }

    public void run() throws IOException {
        Map<String, List<Path>> filtered = StageFolders.filesByExtension(properties.filterDir(), "filter");
        filtered.remove("pdf");
        if (filtered.isEmpty()) {
            throw new StageException("PDF 를 뺀 대상 파일이 없습니다: " + properties.filterDir());
        }
        Map<String, List<PageCountRow>> rowsByExtension = new TreeMap<>();
        int counted = 0;
        int total = 0;
        for (Map.Entry<String, List<Path>> entry : filtered.entrySet()) {
            List<PageCountRow> rows = new ArrayList<>();
            for (Path source : entry.getValue()) {
                PageCountRow row = toRow(entry.getKey(), source);
                rows.add(row);
                total++;
                counted += row.pages() == null ? 0 : 1;
            }
            rowsByExtension.put(entry.getKey(), rows);
        }
        Path file = properties.resultDir().resolve("페이지수_검증_" + StageFolders.timestamp() + ".xlsx");
        PageCountWorkbook.write(file, rowsByExtension);
        log.info("[4/4 report] 완료: 파일 {}개 중 {}개 쪽수 확인 → {}", total, counted, file);
    }

    private PageCountRow toRow(String extension, Path source) throws IOException {
        String title = FileNames.baseName(source.getFileName().toString());
        Path pdf = ConvertStage.pdfPath(properties.pdfDir(), extension, source);
        if (!ConvertStage.isUpToDate(source, pdf)) {
            return new PageCountRow(title, null, "변환 PDF 없음(실패·미실행·미지원 형식)");
        }
        try (PDDocument document = Loader.loadPDF(pdf.toFile())) {
            return new PageCountRow(title, document.getNumberOfPages(), "");
        } catch (IOException e) {
            log.warn("PDF 를 읽지 못했습니다: {} — {}", pdf, e.getMessage());
            return new PageCountRow(title, null, "PDF 읽기 실패");
        }
    }
}
