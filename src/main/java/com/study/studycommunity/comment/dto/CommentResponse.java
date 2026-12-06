package com.study.studycommunity.comment.dto;

import com.study.studycommunity.comment.domain.Comment;

import java.time.LocalDateTime;

// 댓글 조회 DTO
public record CommentResponse(

        Long commentId,
        Long studyId,
        Long memberId,
        String authorNickname,
        String content,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        long version
) {

    public static CommentResponse from(Comment comment){

        return new CommentResponse(
                comment.getId(),
                comment.getStudy().getId(),
                comment.getMember().getId(),
                comment.getMember().getNickname(),
                comment.getContent(),
                comment.getCreatedAt(),
                comment.getUpdatedAt(),
                comment.getVersion()
        );
    }
}
