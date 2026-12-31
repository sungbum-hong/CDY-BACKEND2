package com.cdy.cdy.common.exception;

/** 리소스의 현재 상태 때문에 요청을 처리할 수 없을 때 (409) — 예: 완료한 프로젝트 삭제 */
public class ConflictException extends RuntimeException {
    public ConflictException(String message) {
        super(message);
    }
}
