package com.yoohyeok.pagecheck.support;

import java.text.Normalizer;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** 파일명·문서 제목을 비교할 수 있는 모양으로 다듬는다 */
public final class FileNames {

    public static final String NO_EXTENSION = "_확장자없음";

    /** 1단계에서 같은 이름이 겹칠 때 붙이는 꼬리. 2단계에서 떼고 비교한다 */
    private static final String DUP_MARK = "__dup";
    private static final Pattern DUP_SUFFIX = Pattern.compile("__dup\\d+$");
    private static final Pattern LEADING_NUMBER = Pattern.compile("^(?:\\d{1,3}[.)](?!\\d)|[-•·▪■□○●※])\\s*");
    private static final Pattern DOCUMENT_EXTENSION =
            Pattern.compile("\\.(?:pdf|hwpx?|docx?|xls[xm]?|pptx?|txt)$", Pattern.CASE_INSENSITIVE);

    private FileNames() {
    }

    /** 소문자 확장자. 없으면 빈 문자열 */
    public static String extensionOf(String filename) {
        int dot = filename.lastIndexOf('.');
        return dot <= 0 || dot == filename.length() - 1 ? "" : filename.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    public static String baseName(String filename) {
        return extensionOf(filename).isEmpty() ? filename : filename.substring(0, filename.lastIndexOf('.'));
    }

    public static String withDuplicateMark(String filename, int number) {
        String extension = extensionOf(filename).isEmpty() ? "" : filename.substring(filename.lastIndexOf('.'));
        return baseName(filename) + DUP_MARK + number + extension;
    }

    public static String stripDuplicateMark(String baseName) {
        return DUP_SUFFIX.matcher(baseName).replaceFirst("");
    }

    /** 엑셀 칸의 "1. 문서명.hwp" → "문서명" */
    public static String cleanTitle(String raw) {
        return LEADING_NUMBER.matcher(stripDocumentExtension(raw)).replaceFirst("").strip();
    }

    /**
     * 제목 하나가 가질 수 있는 비교 키. 파일명 자체가 "1. 문서명" 일 수도 있어
     * 번호를 뗀 것과 안 뗀 것을 모두 본다.
     */
    public static Set<String> titleKeys(String raw) {
        Set<String> keys = new LinkedHashSet<>();
        keys.add(key(cleanTitle(raw)));
        keys.add(key(stripDocumentExtension(raw)));
        keys.remove("");
        return keys;
    }

    /** 비교용 키 — 자모 분리(맥 zip)·전각 문자를 합치고, 공백과 대소문자 차이를 없앤다 */
    public static String key(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFKC)
                .replaceAll("[\\s\\p{Z}\\u200B\\uFEFF]+", "")
                .toLowerCase(Locale.ROOT);
    }

    /** 문서가 아닌 부산물(오피스 잠금 파일, 탐색기·맥 메타 파일) */
    public static boolean isJunk(String filename) {
        return filename.startsWith("~$") || filename.startsWith(".")
                || filename.equalsIgnoreCase("Thumbs.db") || filename.equalsIgnoreCase("desktop.ini");
    }

    private static String stripDocumentExtension(String raw) {
        return DOCUMENT_EXTENSION.matcher(raw.strip()).replaceFirst("").strip();
    }
}
