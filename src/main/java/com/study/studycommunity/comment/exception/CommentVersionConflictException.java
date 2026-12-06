package com.study.studycommunity.comment.exception;

public class CommentVersionConflictException extends RuntimeException{

    public CommentVersionConflictException(){
        super("댓글이 다른 요청에 의해 변경되었습니다. " +
                "최신 댓글을 조회한 뒤 다시 시도해주세요.");
    }
}
