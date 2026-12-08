package com.study.studycommunity.comment.controller;

import com.study.studycommunity.comment.dto.CommentHideRequest;
import com.study.studycommunity.comment.dto.CommentModerationPageResponse;
import com.study.studycommunity.comment.dto.CommentModerationResponse;
import com.study.studycommunity.comment.dto.CommentUnhideRequest;
import com.study.studycommunity.comment.service.CommentModerationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/comments")
@RequiredArgsConstructor
public class AdminCommentController {

    private final CommentModerationService moderationService;

    // 댓글 블라인드
    @PatchMapping("/{commentId}/hide")
    public ResponseEntity<CommentModerationResponse> hide(
            @PathVariable("commentId") Long commentId,
            @Valid @RequestBody CommentHideRequest request,
            Authentication authentication
    ){

        CommentModerationResponse response = moderationService.hide(
                authentication.getName(),
                commentId,
                request
        );

        return ResponseEntity.ok(response);
    }

    // 댓글 블라인드 해제
    @PatchMapping("/{commentId}/unhide")
    public ResponseEntity<CommentModerationResponse> unhide(
            @PathVariable("commentId") Long commentId,
            @Valid @RequestBody CommentUnhideRequest request,
            Authentication authentication
    ){

        CommentModerationResponse response = moderationService.unhide(
                authentication.getName(),
                commentId,
                request
        );

        return ResponseEntity.ok(response);
    }

    // 블라인드 댓글 목록
    @GetMapping("/hidden")
    public ResponseEntity<CommentModerationPageResponse> hiddenComments(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            Authentication authentication
    ){

        CommentModerationPageResponse response = moderationService.getHiddenComments(
                authentication.getName(),
                page,
                size
        );

        return ResponseEntity.ok(response);
    }
}
