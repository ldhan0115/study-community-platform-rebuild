package com.study.studycommunity.application.exception;

// 존재하지 않는 참가 신청 처리
public class ApplicationNotFoundException extends RuntimeException{

    public ApplicationNotFoundException(){
        super("존재하지 않는 참가 신청입니다.");
    }
}
