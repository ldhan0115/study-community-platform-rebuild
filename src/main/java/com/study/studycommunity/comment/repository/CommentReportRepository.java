package com.study.studycommunity.comment.repository;

import com.study.studycommunity.comment.domain.CommentReport;
import com.study.studycommunity.comment.domain.CommentReportStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CommentReportRepository extends JpaRepository<CommentReport, Long> {

    // 중복 신고 확인 용
    boolean existsByCommentIdAndReporterMemberId(
            Long commentId,
            Long reporterMemberId
    );


    Page<CommentReport> findByStatus(
            CommentReportStatus status,
            Pageable pageable
    );
}
