package com.study.studycommunity.application.exception;

// 잘못된 신청 상태로 변경 처리
public class InvalidApplicationStatusException extends RuntimeException{

    public InvalidApplicationStatusException(String message){
        super(message);
    }
}
