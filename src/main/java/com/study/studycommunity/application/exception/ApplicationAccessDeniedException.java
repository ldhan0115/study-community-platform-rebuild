package com.study.studycommunity.application.exception;

// 다른 회원의 신청을 취소 시도할 시 사용
public class ApplicationAccessDeniedException extends RuntimeException{

    public ApplicationAccessDeniedException(){
        super("본인의 참가 신청만 취소할 수 있습니다.");
    }
}
