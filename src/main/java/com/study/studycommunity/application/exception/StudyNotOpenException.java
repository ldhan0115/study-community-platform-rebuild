package com.study.studycommunity.application.exception;

// 모집 마감된 스터디에 신청한 경우
public class StudyNotOpenException extends RuntimeException{

    public StudyNotOpenException(String message) {
        super(message);
    }
}
