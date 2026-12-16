package com.yoohyeok.pagecheck.convert;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/** 변환 프로그램(soffice·rhwp)을 자식 프로세스로 돌린다 — 시간 제한, 출력은 작업 폴더의 로그 파일로 */
final class ConvertCommand {

    private static final int LOG_TAIL_CHARS = 500;

    private ConvertCommand() {
    }

    /**
     * @throws PdfConvertException 실행 불가(프로그램 없음)·시간 초과·0 이 아닌 종료 코드
     */
    static void run(List<String> command, Map<String, String> env, Path workDir, Duration timeout) {
        Path log = workDir.resolve("convert.log");
        ProcessBuilder pb = new ProcessBuilder(command)
                .directory(workDir.toFile())
                .redirectErrorStream(true)
                .redirectOutput(log.toFile());
        pb.environment().putAll(env);
        Process process;
        try {
            process = pb.start();
        } catch (IOException e) {
            throw new PdfConvertException("변환 프로그램을 실행하지 못했습니다: " + command.get(0), e);
        }
        try {
            if (!process.waitFor(timeout.toMillis(), TimeUnit.MILLISECONDS)) {
                kill(process);
                throw new PdfConvertException("변환 시간 초과(" + timeout.toSeconds() + "초): " + command.get(0));
            }
        } catch (InterruptedException e) {
            kill(process);
            Thread.currentThread().interrupt();
            throw new PdfConvertException("변환이 중단되었습니다: " + command.get(0), e);
        }
        if (process.exitValue() != 0) {
            throw new PdfConvertException("변환 프로그램이 실패했습니다(exit=" + process.exitValue() + "): " + tail(log));
        }
    }

    /** soffice 는 soffice.bin 을 다시 띄우므로 자식까지 같이 끝낸다 */
    private static void kill(Process process) {
        process.descendants().forEach(ProcessHandle::destroyForcibly);
        process.destroyForcibly();
    }

    static String tail(Path log) {
        try {
            // 윈도우에서는 UTF-8 이 아닌 글자가 섞일 수 있어 깨진 글자를 허용하고 읽는다
            String text = new String(Files.readAllBytes(log), StandardCharsets.UTF_8).trim();
            return text.length() <= LOG_TAIL_CHARS ? text : text.substring(text.length() - LOG_TAIL_CHARS);
        } catch (IOException | RuntimeException e) {
            return "(로그 없음)";
        }
    }
}
