package com.study.studycommunity.comment.repository;

import com.study.studycommunity.comment.domain.Comment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface CommentRepository extends JpaRepository<Comment, Long> {

    // 삭제되지 않은 댓글 조회
    Optional<Comment> findByIdAndStudy_IdAndDeletedAtIsNull(
            Long commentId,
            Long studyId
    );

    // 특정 스터디의 삭제되지 않은 댓글 목록 조회
    @EntityGraph(attributePaths = "member")
    @Query(
            value = """
                    SELECT c
                    FROM Comment c
                    WHERE c.study.id = :studyId
                    AND c.deletedAt IS NULL
                    AND c.hiddenAt IS NULL
                    """,
            countQuery = """
                    SELECT COUNT(c)
                    FROM Comment c
                    WHERE c.study.id = :studyId
                    AND c.deletedAt IS NULL
                    AND c.hiddenAt IS NULL
                    """
    )
    Page<Comment> findPageByStudyId(
            @Param("studyId") Long studyId,
            Pageable pageable
    );

    // 블라인드 대상 댓글 조회
    Optional<Comment> findByIdAndDeletedAtIsNull(Long commentId);

    // 블라인드 댓글 목록 조회
    @EntityGraph(attributePaths = "member")
    @Query(
            value = """
                    SELECT c
                    FROM Comment c
                    WHERE c.hiddenAt IS NOT NULL
                    AND c.deletedAt IS NULL
                    """,
            countQuery = """
                    SELECT COUNT(c)
                    FROM Comment c
                    WHERE c.hiddenAt IS NOT NULL
                    AND c.deletedAt IS NULL
                    """
    )
    Page<Comment> findHiddenComments(Pageable pageable);
}
