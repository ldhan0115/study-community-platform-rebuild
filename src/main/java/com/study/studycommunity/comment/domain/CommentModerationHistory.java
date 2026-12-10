package com.study.studycommunity.comment.domain;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "comment_moderation_history")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CommentModerationHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "history_id")
    private Long id;

    @Column(name = "comment_id", nullable = false)
    private Long commentId;

    @Column(name = "actor_member_Id", nullable = false)
    private Long actorMemberId;

    @Column(name = "report_id")
    private Long reportId;

    @Enumerated(EnumType.STRING)
    @Column(name = "action", nullable = false, length = 30)
    private CommentModerationAction action;

    @Column(name = "details", nullable = false, length = 255)
    private String details;

    @CreationTimestamp
    @Column(name = "changed_at", nullable = false, updatable = false)
    private LocalDateTime changedAt;

    private CommentModerationHistory(
            Long commentId,
            Long actorMemberId,
            Long reportId,
            CommentModerationAction action,
            String details
    ){

        this.commentId = commentId;
        this.actorMemberId = actorMemberId;
        this.reportId = reportId;
        this.action = action;
        this.details = details;
    }

    public static CommentModerationHistory of(
            Long commentId,
            Long actorMemberId,
            Long reportId,
            CommentModerationAction action,
            String details
    ){

        if(commentId == null
                || actorMemberId == null
                || action == null){
            throw new IllegalArgumentException(
                    "댓글, 처리자, 작업 종류는 필수입니다."
            );
        }

        if(details == null
                || details.isBlank()
                || details.length() > 255){

            throw new IllegalArgumentException(
                    "처리 내용은 1~255자여야 합니다."
            );
        }

        return new CommentModerationHistory(
                commentId,
                actorMemberId,
                reportId,
                action,
                details.trim()
        );

    }

}
