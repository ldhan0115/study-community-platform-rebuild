package com.study.studycommunity.comment.exception;

// 블라인드된 댓글 관련 잘못된 변경에 사용
public class CommentModerationConflictException extends RuntimeException{

    public CommentModerationConflictException(String message){
        super(message);
    }
}
