package com.study.studycommunity.comment.exception;

// 관리자 권한 확인에 사용
public class AdminAccessDeniedException extends RuntimeException{

    public AdminAccessDeniedException(){
        super("관리자 권한이 필요합니다.");
    }
}
