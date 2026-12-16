package com.yoohyeok.pagecheck;

/** 사용자가 고칠 수 있는 이유(폴더 비어 있음, 엑셀 없음 등)로 단계를 멈출 때 */
public class StageException extends RuntimeException {

    public StageException(String message) {
        super(message);
    }
}
