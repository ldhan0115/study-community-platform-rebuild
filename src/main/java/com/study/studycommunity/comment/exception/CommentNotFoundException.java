package com.study.studycommunity.comment.exception;

// 존재하지 않거나 삭제된 댓글 조회 시 사용
public class CommentNotFoundException extends RuntimeException{

    public CommentNotFoundException(){
        super("존재하지 않거나 삭제된 댓글입니다.");
    }
}
