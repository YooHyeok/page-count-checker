package com.yoohyeok.pagecheck.reference;

import com.yoohyeok.pagecheck.StageException;
import com.yoohyeok.pagecheck.config.CheckerProperties;
import com.yoohyeok.pagecheck.support.FileNames;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** reference/ 폴더의 정확도테스트 엑셀(또는 텍스트 파일)에서 근거문서 제목을 모은다 */
@Component
public class ReferenceReader {

    private static final Logger log = LoggerFactory.getLogger(ReferenceReader.class);
    private static final String HEADER = "근거문서";
    private static final int HEADER_SEARCH_ROWS = 10;

    private final CheckerProperties properties;

    public ReferenceReader(CheckerProperties properties) {
        this.properties = properties;
    }

    public List<ReferenceTitle> read() throws IOException {
        if (properties.textReference()) {
            return readText(findFile(Set.of("txt"), "텍스트 파일(.txt)"));
        }
        Path file = findFile(Set.of("xlsx", "xlsm", "xls"), "정확도테스트 엑셀");
        Set<String> excluded = properties.excludeSheets().stream().map(FileNames::key).collect(Collectors.toSet());
        List<ReferenceTitle> titles = new ArrayList<>();
        // 스트림으로 읽는다 — 파일로 열면 닫을 때 원본 엑셀에 손댈 여지가 있다
        try (InputStream in = Files.newInputStream(file); Workbook workbook = WorkbookFactory.create(in)) {
            DataFormatter formatter = new DataFormatter();
            formatter.setUseCachedValuesForFormulaCells(true);
            for (Sheet sheet : workbook) {
                if (excluded.contains(FileNames.key(sheet.getSheetName()))) {
                    continue;
                }
                List<ReferenceTitle> found = readSheet(sheet, formatter);
                log.info("근거문서 읽음: 시트={}, {}건", sheet.getSheetName(), found.size());
                titles.addAll(found);
            }
        }
        if (titles.isEmpty()) {
            throw new StageException("엑셀에서 '" + HEADER + "' 값을 하나도 찾지 못했습니다: " + file);
        }
        return titles;
    }

    /** 한 줄에 제목 하나. 앞뒤 공백을 떼고 빈 줄은 건너뛴다 */
    private List<ReferenceTitle> readText(Path file) throws IOException {
        List<String> lines = readLines(file);
        List<ReferenceTitle> titles = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            // 메모장이 파일 맨 앞에 붙이는 BOM 은 공백이 아니라 strip 으로 안 떨어진다
            String line = lines.get(i).replace("\uFEFF", "").strip();
            ReferenceTitle title = new ReferenceTitle(file.getFileName().toString(), i + 1, line);
            if (!title.title().isEmpty()) {
                titles.add(title);
            }
        }
        if (titles.isEmpty()) {
            throw new StageException("텍스트 파일에 문서 제목이 없습니다: " + file);
        }
        log.info("근거문서 읽음: 파일={}, {}건", file.getFileName(), titles.size());
        return titles;
    }

    /** UTF-8 로 읽고, 아니면 메모장의 ANSI(MS949)로 읽는다 */
    private static List<String> readLines(Path file) throws IOException {
        try {
            return Files.readAllLines(file, StandardCharsets.UTF_8);
        } catch (CharacterCodingException e) {
            return Files.readAllLines(file, Charset.forName("MS949"));
        }
    }

    private List<ReferenceTitle> readSheet(Sheet sheet, DataFormatter formatter) {
        Cell header = findHeader(sheet, formatter);
        if (header == null) {
            log.warn("'{}' 머리글이 없어 건너뜁니다: 시트={}", HEADER, sheet.getSheetName());
            return List.of();
        }
        List<ReferenceTitle> titles = new ArrayList<>();
        for (int r = header.getRowIndex() + 1; r <= sheet.getLastRowNum(); r++) {
            Row row = sheet.getRow(r);
            if (row == null) {
                continue;
            }
            for (String line : formatter.formatCellValue(row.getCell(header.getColumnIndex())).split("\\R")) {
                ReferenceTitle title = new ReferenceTitle(sheet.getSheetName(), r + 1, line.strip());
                if (!title.title().isEmpty()) {
                    titles.add(title);
                }
            }
        }
        return titles;
    }

    private static Cell findHeader(Sheet sheet, DataFormatter formatter) {
        for (int r = 0; r < HEADER_SEARCH_ROWS; r++) {
            Row row = sheet.getRow(r);
            if (row == null) {
                continue;
            }
            for (Cell cell : row) {
                if (HEADER.equals(FileNames.key(formatter.formatCellValue(cell)))) {
                    return cell;
                }
            }
        }
        return null;
    }

    private Path findFile(Set<String> extensions, String label) throws IOException {
        Path dir = properties.referenceDir();
        if (!Files.isDirectory(dir)) {
            throw new StageException("폴더가 없습니다: " + dir);
        }
        try (Stream<Path> children = Files.list(dir)) {
            List<Path> files = children
                    .filter(file -> !FileNames.isJunk(file.getFileName().toString()))
                    .filter(file -> extensions
                            .contains(FileNames.extensionOf(file.getFileName().toString())))
                    .toList();
            if (files.size() != 1) {
                throw new StageException(dir + " 에 " + label + " 1개만 넣어 주세요(현재 " + files.size() + "개)");
            }
            return files.get(0);
        }
    }
}
