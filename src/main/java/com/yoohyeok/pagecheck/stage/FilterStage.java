package com.yoohyeok.pagecheck.stage;

import com.yoohyeok.pagecheck.config.CheckerProperties;
import com.yoohyeok.pagecheck.reference.ReferenceReader;
import com.yoohyeok.pagecheck.reference.ReferenceTitle;
import com.yoohyeok.pagecheck.support.FileNames;
import com.yoohyeok.pagecheck.support.ListWorkbook;
import com.yoohyeok.pagecheck.support.StageFolders;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** 2단계: 근거문서와 이름이 같은 파일만 고른다. 이름이 겹치면 수정일이 가장 최근인 것 하나만 쓴다 */
@Component
public class FilterStage {

    private static final Logger log = LoggerFactory.getLogger(FilterStage.class);
    private static final String PREVIOUS = "flatten";
    /** 너무 짧은 이름끼리는 포함 관계만으로 비슷하다고 보지 않는다 */
    private static final int SIMILAR_MIN_LENGTH = 4;
    private static final int SIMILAR_LIMIT = 5;

    private final CheckerProperties properties;
    private final ReferenceReader referenceReader;

    public FilterStage(CheckerProperties properties, ReferenceReader referenceReader) {
        this.properties = properties;
        this.referenceReader = referenceReader;
    }

    public void run() throws IOException {
        List<ReferenceTitle> titles = referenceReader.read();
        Map<String, List<Path>> flattened = StageFolders.filesByExtension(properties.flattenDir(), PREVIOUS);
        Path output = properties.filterDir();
        StageFolders.startFresh(output);

        Map<String, ReferenceTitle> titleByKey = new LinkedHashMap<>();
        for (ReferenceTitle title : titles) {
            title.keys().forEach(key -> titleByKey.putIfAbsent(key, title));
        }

        Set<String> matchedKeys = new HashSet<>();
        Map<String, String> allFiles = new TreeMap<>();
        Map<String, Integer> counts = new TreeMap<>();
        List<List<Object>> matchedRows = new ArrayList<>();
        List<List<Object>> duplicateRows = new ArrayList<>();
        for (Map.Entry<String, List<Path>> entry : flattened.entrySet()) {
            String extension = entry.getKey();
            for (Map.Entry<String, List<Path>> group : groupByKey(entry.getValue()).entrySet()) {
                List<Path> candidates = group.getValue();
                allFiles.putIfAbsent(group.getKey(), candidates.get(0).getFileName().toString());
                ReferenceTitle title = titleByKey.get(group.getKey());
                if (title == null) {
                    continue;
                }
                matchedKeys.add(group.getKey());
                Path latest = latestOf(candidates);
                String filename = originalName(latest);
                Files.copy(latest, Files.createDirectories(output.resolve(extension)).resolve(filename),
                        StandardCopyOption.COPY_ATTRIBUTES);
                counts.merge(extension, 1, Integer::sum);
                matchedRows.add(List.of(extension, title.title(), filename, latest.getFileName().toString(),
                        candidates.size()));
                if (candidates.size() > 1) {
                    for (Path candidate : candidates) {
                        duplicateRows.add(List.of(extension, title.title(), candidate.getFileName().toString(),
                                Files.getLastModifiedTime(candidate).toString(),
                                candidate.equals(latest) ? "선택" : ""));
                    }
                }
            }
        }

        List<List<Object>> missingRows = missingRows(titles, matchedKeys, allFiles);
        try (ListWorkbook list = new ListWorkbook()) {
            list.addSheet("매칭", List.of("확장자", "근거문서", "파일명", "1단계 파일명", "같은 이름 수"), matchedRows);
            list.addSheet("미발견", List.of("근거문서", "엑셀 원문", "처음 나온 시트", "행", "나온 횟수", "비슷한 파일"), missingRows);
            list.addSheet("중복", List.of("확장자", "근거문서", "1단계 파일명", "수정일(UTC)", "선택"), duplicateRows);
            list.save(output.resolve("_필터결과.xlsx"));
        }
        log.info("[2/4 filter] 완료: 일치 파일 {}개 {}, 못 찾은 근거문서 {}건(_필터결과.xlsx 의 미발견 시트)",
                matchedRows.size(), counts, missingRows.size());
    }

    private static Map<String, List<Path>> groupByKey(List<Path> files) {
        Map<String, List<Path>> groups = new TreeMap<>();
        for (Path file : files) {
            String key = FileNames.key(FileNames.baseName(originalName(file)));
            groups.computeIfAbsent(key, ignored -> new ArrayList<>()).add(file);
        }
        return groups;
    }

    /** 1단계가 붙인 중복 꼬리를 뗀 파일명 */
    private static String originalName(Path file) {
        String filename = file.getFileName().toString();
        String base = FileNames.baseName(filename);
        return FileNames.stripDuplicateMark(base) + filename.substring(base.length());
    }

    private static Path latestOf(List<Path> candidates) throws IOException {
        Path latest = candidates.get(0);
        for (Path candidate : candidates) {
            if (Files.getLastModifiedTime(candidate).compareTo(Files.getLastModifiedTime(latest)) > 0) {
                latest = candidate;
            }
        }
        return latest;
    }

    private static List<List<Object>> missingRows(List<ReferenceTitle> titles, Set<String> matchedKeys,
                                                  Map<String, String> allFiles) {
        Map<String, List<ReferenceTitle>> missing = new LinkedHashMap<>();
        for (ReferenceTitle title : titles) {
            if (title.keys().stream().noneMatch(matchedKeys::contains)) {
                missing.computeIfAbsent(FileNames.key(title.title()), ignored -> new ArrayList<>()).add(title);
            }
        }
        List<List<Object>> rows = new ArrayList<>();
        for (Map.Entry<String, List<ReferenceTitle>> entry : missing.entrySet()) {
            ReferenceTitle first = entry.getValue().get(0);
            rows.add(List.of(first.title(), first.raw(), first.sheet(), first.row(), entry.getValue().size(),
                    similarFiles(entry.getKey(), allFiles)));
        }
        return rows;
    }

    /** 이름이 서로 포함되는 파일 — 자동으로 고르지 않고 눈으로 확인할 단서로만 적는다 */
    private static String similarFiles(String titleKey, Map<String, String> allFiles) {
        List<String> similar = new ArrayList<>();
        for (Map.Entry<String, String> file : allFiles.entrySet()) {
            String fileKey = file.getKey();
            boolean comparable = Math.min(titleKey.length(), fileKey.length()) >= SIMILAR_MIN_LENGTH;
            if (comparable && (fileKey.contains(titleKey) || titleKey.contains(fileKey))) {
                similar.add(file.getValue());
            }
            if (similar.size() == SIMILAR_LIMIT) {
                break;
            }
        }
        return String.join(" / ", similar);
    }
}
