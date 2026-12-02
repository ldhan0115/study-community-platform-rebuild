package com.study.studycommunity.application.exception;

public class ApplicationHistoryAccessDeniedException extends RuntimeException{

    public ApplicationHistoryAccessDeniedException(){
        super("해당 참가 신청의 변경 이력을 조회할 권한이 없습니다.");
    }
}
