package com.study.studycommunity.application.exception;

// 모집 정원 초과 처리
public class StudyCapacityExceededException extends RuntimeException{

    public StudyCapacityExceededException(){
        super("스터디 모집 정원이 가득 찼습니다.");
    }
}
