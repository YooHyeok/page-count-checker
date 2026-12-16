package com.yoohyeok.pagecheck.support;

import com.yoohyeok.pagecheck.StageException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Stream;

/** 단계 폴더 다루기. 어떤 경우에도 파일을 지우지 않는다 */
public final class StageFolders {

    private static final Logger log = LoggerFactory.getLogger(StageFolders.class);
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");

    private StageFolders() {
    }

    public static String timestamp() {
        return LocalDateTime.now().format(STAMP);
    }

    /** 빈 단계 폴더를 만든다. 이전 결과가 있으면 지우지 않고 이름을 바꿔 남긴다 */
    public static void startFresh(Path dir) throws IOException {
        if (Files.isDirectory(dir) && !isEmpty(dir)) {
            Path kept = dir.resolveSibling(dir.getFileName() + "_이전_" + timestamp());
            try {
                Files.move(dir, kept);
            } catch (IOException e) {
                throw new StageException("이전 결과 폴더의 이름을 바꾸지 못했습니다. 안의 파일이나 폴더가 열려 있으면 닫고 다시 실행하세요: "
                        + dir + " (" + e + ")");
            }
            log.info("이전 결과를 보관했습니다: {}", kept.getFileName());
        }
        Files.createDirectories(dir);
    }

    /** 확장자 폴더별 파일 목록(이름순). "_" 로 시작하는 목록 파일·보관 폴더는 뺀다 */
    public static Map<String, List<Path>> filesByExtension(Path stageDir, String previousStage) throws IOException {
        if (!Files.isDirectory(stageDir)) {
            throw new StageException(stageDir + " 폴더가 없습니다. 먼저 " + previousStage + " 단계를 실행하세요");
        }
        List<Path> folders;
        try (Stream<Path> children = Files.list(stageDir)) {
            folders = children.filter(Files::isDirectory).filter(StageFolders::isExtensionFolder).toList();
        }
        Map<String, List<Path>> result = new TreeMap<>();
        for (Path folder : folders) {
            try (Stream<Path> children = Files.list(folder)) {
                List<Path> files = children.filter(Files::isRegularFile)
                        .filter(file -> !FileNames.isJunk(file.getFileName().toString()))
                        .sorted()
                        .toList();
                if (!files.isEmpty()) {
                    result.put(folder.getFileName().toString(), files);
                }
            }
        }
        return result;
    }

    private static boolean isExtensionFolder(Path folder) {
        String name = folder.getFileName().toString();
        return !name.startsWith("_") || name.equals(FileNames.NO_EXTENSION);
    }

    private static boolean isEmpty(Path dir) throws IOException {
        try (Stream<Path> children = Files.list(dir)) {
            return children.findAny().isEmpty();
        }
    }
}
