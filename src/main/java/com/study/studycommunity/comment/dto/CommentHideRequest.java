package com.study.studycommunity.comment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

// 관리자 댓글 블라인드 요청 DTO
public record CommentHideRequest(

        @NotBlank(message = "블라인드 사유를 입력해주세요.")
        @Size(max = 255)
        String reason,

        @NotNull(message = "댓글 버전이 필요합니다.")
        @PositiveOrZero
        Long expectedVersion
) {
}
