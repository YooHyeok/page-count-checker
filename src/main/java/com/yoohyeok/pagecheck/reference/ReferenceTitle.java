package com.yoohyeok.pagecheck.reference;

import com.yoohyeok.pagecheck.support.FileNames;

import java.util.Set;

/** 엑셀의 근거문서 한 줄. 한 칸에 여러 줄이면 줄마다 하나씩 생긴다 */
public record ReferenceTitle(String sheet, int row, String raw) {

    public String title() {
        return FileNames.cleanTitle(raw);
    }

    public Set<String> keys() {
        return FileNames.titleKeys(raw);
    }
}
