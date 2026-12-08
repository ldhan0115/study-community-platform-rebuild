package com.study.studycommunity.comment.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

public record CommentUnhideRequest(

        @NotNull
        @PositiveOrZero
        Long expectedVersion
) {
}
