package com.study.studycommunity.comment.dto;

import com.study.studycommunity.comment.domain.Comment;
import org.springframework.data.domain.Page;

import java.util.List;

// 댓글 페이지 응답 DTO
public record CommentPageResponse(

        List<CommentResponse> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last,
        boolean hasNext
) {

    public static CommentPageResponse from(Page<Comment> page){

        List<CommentResponse> content = page.getContent()
                .stream()
                .map(CommentResponse::from)
                .toList();

        return new CommentPageResponse(
                content,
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
