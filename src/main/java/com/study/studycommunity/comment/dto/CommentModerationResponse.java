package com.study.studycommunity.comment.dto;

import com.study.studycommunity.comment.domain.Comment;

import java.time.LocalDateTime;

// 댓글 관리자 응답 DTO
public record CommentModerationResponse(

        Long commentId,
        Long studyId,
        Long authorMemberId,
        String authorNickname,
        String content,
        long version,

        LocalDateTime hiddenAt,
        Long hiddenByMemberId,
        String hiddenReason
) {

    public static CommentModerationResponse from(Comment comment){

        return new CommentModerationResponse(
                comment.getId(),
                comment.getStudy().getId(),
                comment.getMember().getId(),
                comment.getMember().getNickname(),
                comment.getContent(),
                comment.getVersion(),
                comment.getHiddenAt(),
                comment.getHiddenByMemberId(),
                comment.getHiddenReason()
        );
    }
}
