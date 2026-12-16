package com.yoohyeok.pagecheck.convert;

/** PDF 변환 실패(외부 프로그램 오류·시간 초과·빈 결과) */
public class PdfConvertException extends RuntimeException {

    public PdfConvertException(String message) {
        super(message);
    }

    public PdfConvertException(String message, Throwable cause) {
        super(message, cause);
    }
}
