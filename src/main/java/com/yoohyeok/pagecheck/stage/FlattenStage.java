package com.yoohyeok.pagecheck.stage;

import com.yoohyeok.pagecheck.StageException;
import com.yoohyeok.pagecheck.config.CheckerProperties;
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
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

/** 1단계: input/ 을 하위 폴더까지 훑어 확장자별 폴더 하나로 모은다. 원본은 읽기만 한다 */
@Component
public class FlattenStage {

    private static final Logger log = LoggerFactory.getLogger(FlattenStage.class);

    private final CheckerProperties properties;

    public FlattenStage(CheckerProperties properties) {
        this.properties = properties;
    }

    public void run() throws IOException {
        Path input = properties.inputDir();
        List<Path> sources = findSources(input);
        if (sources.isEmpty()) {
            throw new StageException(input + " 에 파일이 없습니다. 원본 폴더를 통째로 넣어 주세요");
        }
        Path output = properties.flattenDir();
        StageFolders.startFresh(output);

        Map<String, Integer> counts = new TreeMap<>();
        List<List<Object>> rows = new ArrayList<>();
        for (Path source : sources) {
            String filename = source.getFileName().toString();
            String extension = FileNames.extensionOf(filename);
            String folder = extension.isEmpty() ? FileNames.NO_EXTENSION : extension;
            Path target = freeTarget(Files.createDirectories(output.resolve(folder)), filename);
            // 수정일을 유지한다 — 2단계가 최신 파일을 고르는 기준이다
            Files.copy(source, target, StandardCopyOption.COPY_ATTRIBUTES);
            counts.merge(folder, 1, Integer::sum);
            rows.add(List.of(folder, target.getFileName().toString(), input.relativize(source).toString(),
                    Files.getLastModifiedTime(source).toString(), Files.size(source)));
        }
        try (ListWorkbook list = new ListWorkbook()) {
            list.addSheet("평탄화", List.of("확장자", "저장된 파일명", "원본 경로", "수정일(UTC)", "크기(byte)"), rows);
            list.save(output.resolve("_평탄화목록.xlsx"));
        }
        // 한 줄에 파일명 하나. 같은 이름은 한 번만 적는다
        Files.write(output.resolve("_파일명목록.txt"),
                sources.stream().map(source -> source.getFileName().toString()).distinct().sorted().toList());
        log.info("[1/4 flatten] 완료: 총 {}개 {}", sources.size(), counts);
    }

    private static List<Path> findSources(Path input) throws IOException {
        if (!Files.isDirectory(input)) {
            throw new StageException("폴더가 없습니다: " + input);
        }
        try (Stream<Path> paths = Files.walk(input)) {
            return paths.filter(Files::isRegularFile)
                    .filter(path -> !FileNames.isJunk(path.getFileName().toString()))
                    .sorted()
                    .toList();
        }
    }

    private static Path freeTarget(Path folder, String filename) {
        Path target = folder.resolve(filename);
        for (int n = 2; Files.exists(target); n++) {
            target = folder.resolve(FileNames.withDuplicateMark(filename, n));
        }
        return target;
    }
}
