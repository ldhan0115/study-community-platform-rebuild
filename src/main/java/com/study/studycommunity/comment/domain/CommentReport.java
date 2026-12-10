package com.study.studycommunity.comment.domain;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "comment_report")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Getter
public class CommentReport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "report_id")
    private Long id;

    @Column(name = "comment_id", nullable = false)
    private Long commentId;

    @Column(name = "reporter_member_id", nullable = false)
    private Long reporterMemberId;

    @Column(name = "reason", nullable = false, length = 255)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private CommentReportStatus status;

    @Column(name = "reviewed_by_member_id")
    private Long reviewedByMemberId;

    @Column(name = "reviewed_at")
    private LocalDateTime reviewedAt;

    @Column(name = "review_note", length = 255)
    private String reviewNote;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    private CommentReport(Long commentId,
                          Long reporterMemberId,
                          String reason) {

        this.commentId = commentId;
        this.reporterMemberId = reporterMemberId;
        this.reason = reason;
        this.status = CommentReportStatus.PENDING;
    }

    public static CommentReport create(
            Long commentId,
            Long reporterMemberId,
            String reason
    ){

        if(commentId == null || reporterMemberId == null){
            throw new IllegalArgumentException(
                    "댓글과 신고자 ID는 필수입니다."
            );
        }

        validateText(reason);

        return new CommentReport(
                commentId,
                reporterMemberId,
                reason
        );
    }

    // 신고 승인
    public void accept(Long adminId, String note){
        review(adminId, note, CommentReportStatus.ACCEPTED);
    }

    // 신고 기각
    public void reject(Long adminId, String note){
        review(adminId, note, CommentReportStatus.REJECTED);
    }

    // 신고 처리
    private void review(
            Long adminId,
            String note,
            CommentReportStatus targetStatus
    ){

        if(status != CommentReportStatus.PENDING){
            throw new IllegalStateException(
                    "이미 처리된 신고입니다."
            );
        }

        if(adminId == null){
            throw new IllegalArgumentException(
                    "처리 관리자 ID가 필요합니다."
            );
        }

        validateText(note);

        this.status = targetStatus;
        this.reviewedByMemberId = adminId;
        this.reviewNote = note.trim();
        this.reviewedAt = LocalDateTime.now();
    }

    // 내용 검증
    private static void validateText(String value){
        if(value == null
                || value.isBlank()
                || value.length() > 255){

            throw new IllegalArgumentException(
                    "내용은 1~255자로 입력해야 합니다."
            );
        }
    }
}
