package com.yoohyeok.pagecheck.convert;

import java.nio.file.Path;
import java.util.Set;

/**
 * 문서 한 건을 PDF 로 바꾸는 변환기(형식별 구현). 새 형식·새 엔진은 구현 빈을 하나 더하면
 * {@code ConvertStage} 가 확장자로 골라 쓴다.
 */
public interface PdfConverter {

    /** 맡는 확장자 — 소문자, 점 없음 */
    Set<String> extensions();

    /**
     * @param source  원본 파일(확장자가 붙은 임시파일)
     * @param workDir 이 작업만 쓰는 임시 폴더 — 결과·프로필 등을 여기에 만든다(호출부가 통째로 지운다)
     * @return 만들어진 PDF 경로(workDir 안)
     * @throws PdfConvertException 변환 실패·시간 초과·결과 없음
     */
    Path convert(Path source, Path workDir);
}
