package com.yoohyeok.pagecheck.support;

import org.junit.jupiter.api.Test;

import java.text.Normalizer;

import static org.assertj.core.api.Assertions.assertThat;

/** 엑셀의 근거문서 표기와 실제 파일명이 같은 키로 모이는지 확인한다 */
class FileNamesTest {

    @Test
    void numberedTitle_matchesPlainAndNumberedFilename() {
        assertThat(FileNames.titleKeys("1. 사내교육 ABC캠퍼스 매뉴얼"))
                .contains(FileNames.key("사내교육 abc캠퍼스  매뉴얼"), FileNames.key("1. 사내교육 ABC캠퍼스 매뉴얼"));
    }

    @Test
    void decomposedHangul_matchesComposedHangul() {
        String decomposed = Normalizer.normalize("전자도서관 매뉴얼", Normalizer.Form.NFD);
        assertThat(FileNames.key(decomposed)).isEqualTo(FileNames.key("전자도서관 매뉴얼"));
    }

    @Test
    void yearAndVersionNumber_areNotStripped() {
        assertThat(FileNames.cleanTitle("2022년 점검 결과")).isEqualTo("2022년 점검 결과");
        assertThat(FileNames.cleanTitle("2.5 버전 안내.hwp")).isEqualTo("2.5 버전 안내");
    }

    @Test
    void duplicateMark_isRemovedAgain() {
        String marked = FileNames.withDuplicateMark("매뉴얼.v1.HWP", 2);
        assertThat(marked).isEqualTo("매뉴얼.v1__dup2.HWP");
        assertThat(FileNames.stripDuplicateMark(FileNames.baseName(marked))).isEqualTo("매뉴얼.v1");
    }
}
