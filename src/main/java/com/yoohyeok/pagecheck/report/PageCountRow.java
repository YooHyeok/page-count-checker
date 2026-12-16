package com.yoohyeok.pagecheck.report;

/** 검증 엑셀의 한 줄. pages 가 null 이면 쪽수를 세지 못한 것이고 이유는 note 에 있다 */
public record PageCountRow(String title, Integer pages, String note) {
}
