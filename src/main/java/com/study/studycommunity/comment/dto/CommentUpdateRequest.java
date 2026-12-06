package com.study.studycommunity.comment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record CommentUpdateRequest(

        @NotBlank(message = "댓글 내용을 입력해주세요.")
        @Size(
                max = 1000,
                message = "댓글은 1000자 이내로 입력해주세요."
        )
        String content,

        @NotNull(message = "댓글 버전은 필수입니다.")
        @PositiveOrZero(message = "댓글 버전은 0 이상이어야 합니다.")
        Long expectedVersion

) {
}
