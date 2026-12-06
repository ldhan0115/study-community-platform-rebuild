package com.study.studycommunity.comment.controller;

import com.study.studycommunity.comment.dto.CommentCreateRequest;
import com.study.studycommunity.comment.dto.CommentPageResponse;
import com.study.studycommunity.comment.dto.CommentResponse;
import com.study.studycommunity.comment.dto.CommentUpdateRequest;
import com.study.studycommunity.comment.service.CommentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/studies/{studyId}/comments")
@RequiredArgsConstructor
public class CommentController {

    private final CommentService commentService;

    // 댓글 작성
    @PostMapping
    public ResponseEntity<CommentResponse> create(
            @PathVariable("studyId") Long studyId,
            @Valid @RequestBody CommentCreateRequest request,
            Authentication authentication
    ){

        CommentResponse response = commentService.create(
                authentication.getName(),
                studyId,
                request
        );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }

    // 댓글 목록 조회
    @GetMapping
    public ResponseEntity<CommentPageResponse> getComments(
            @PathVariable("studyId") Long studyId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ){

        CommentPageResponse response = commentService.getComments(
                studyId,
                page,
                size
        );

        return ResponseEntity.ok(response);
    }

    // 댓글 수정
    @PatchMapping("/{commentId}")
    public ResponseEntity<CommentResponse> update(
            @PathVariable("studyId") Long studyId,
            @PathVariable("commentId") Long commentId,
            @Valid @RequestBody CommentUpdateRequest request,
            Authentication authentication
    ){

        CommentResponse response = commentService.update(
                authentication.getName(),
                studyId,
                commentId,
                request
        );

        return ResponseEntity.ok(response);
    }

    // 댓글 논리 삭제
    @DeleteMapping("/{commentId}")
    public ResponseEntity<Void> delete(
            @PathVariable("studyId") Long studyId,
            @PathVariable("commentId") Long commentId,
            @RequestParam("expectedVersion") long expectedVersion,
            Authentication authentication
    ){

        commentService.delete(
                authentication.getName(),
                studyId,
                commentId,
                expectedVersion
        );

        return ResponseEntity.noContent().build();
    }
}
