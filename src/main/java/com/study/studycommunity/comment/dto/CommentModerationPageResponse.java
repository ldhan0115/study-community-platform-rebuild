package com.study.studycommunity.comment.dto;

import com.study.studycommunity.comment.domain.Comment;
import org.springframework.data.domain.Page;

import java.util.List;

// 블라인드 댓글 페이지 목록 DTO
public record CommentModerationPageResponse(

        List<CommentModerationResponse> content,

        int page,
        int size,

        long totalElements,
        int totalPages,

        boolean first,
        boolean last,
        boolean hasNext
) {

    public static CommentModerationPageResponse from(
            Page<Comment> page
    ){

        return new CommentModerationPageResponse(
                page.getContent()
                        .stream()
                        .map(CommentModerationResponse::from)
                        .toList(),

                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.isFirst(),
                page.isLast(),
                page.hasNext()
        );
    }
}
