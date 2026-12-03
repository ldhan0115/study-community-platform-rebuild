package com.study.studycommunity.comment.exception;

// 다른 회원의 댓글에 접근할 경우 사용
public class CommentAccessDeniedException extends RuntimeException{

    public CommentAccessDeniedException(){
        super("본인이 작성한 댓글만 수정하거나 삭제할 수 있습니다.");
    }
}
