package com.study.studycommunity.comment.domain;

import com.study.studycommunity.comment.exception.CommentModerationConflictException;
import com.study.studycommunity.member.domain.Member;
import com.study.studycommunity.study.domain.Study;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Entity
@Table(name = "comment")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Getter
public class Comment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "comment_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "study_id", nullable = false)
    private Study study;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id", nullable = false)
    private Member member;

    @Column(name = "content", nullable = false, length = 1000)
    private String content;

    @Column(name = "created_at", nullable = false, updatable = false)
    @CreationTimestamp
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    @UpdateTimestamp
    private LocalDateTime updatedAt;

    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;

    @Column(name = "hidden_at")
    private LocalDateTime hiddenAt;

    @Column(name = "hidden_by_member_id")
    private Long hiddenByMemberId;

    @Column(name = "hidden_reason", length = 255)
    private String hiddenReason;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    private Comment(
            Study study,
            Member member,
            String content
    ){

        this.study = study;
        this.member = member;
        this.content = content;
    }

    // 댓글 생성 -> 팩토리 메서드
    public static Comment create(
            Study study,
            Member member,
            String content
    ){

        validateContent(content);

        if(study == null || member == null){
            throw new IllegalArgumentException(
                    "스터디와 작성자는 필수입니다."
            );
        }

        return new Comment(study, member, content);
    }

    // 댓글 수정
    public void update(String content){

        if(deletedAt != null){
            throw new IllegalStateException(
                    "삭제된 댓글은 수정할 수 없습니다."
            );
        }

        if(hiddenAt != null){
            throw new CommentModerationConflictException(
                    "블라인드된 댓글은 수정할 수 없습니다."
            );
        }


        validateContent(content);
        this.content = content;
    }

    // 댓글 논리 삭제
    public void delete(){

        if(deletedAt != null){
            throw new IllegalStateException(
                    "이미 삭제된 댓글입니다."
            );
        }

        this.deletedAt = LocalDateTime.now();
    }

    // 댓글 블라인드 처리
    public void hide(
            Long adminMemberId,
            String reason
    ) {

        if (deletedAt != null) {
            throw new CommentModerationConflictException(
                    "삭제된 댓글은 블라인드 처리할 수 없습니다."
            );
        }

        if (hiddenAt != null) {
            throw new CommentModerationConflictException(
                    "이미 블라인드 처리된 댓글입니다."
            );
        }

        if (adminMemberId == null) {
            throw new IllegalArgumentException(
                    "관리자 ID는 필수입니다."
            );
        }

        if (reason == null
                || reason.isBlank()
                || reason.length() > 255) {

            throw new IllegalArgumentException(
                    "블라인드 사유는 1~255자로 입력해야 합니다."
            );
        }

            this.hiddenAt = LocalDateTime.now();
            this.hiddenByMemberId = adminMemberId;
            this.hiddenReason = reason.trim();
        }

    // 댓글 블라인드 해제
    public void unhide(){

        if(deletedAt != null){
             throw new CommentModerationConflictException(
                     "삭제된 댓글은 블라인드를 해제할 수 없습니다."
             );
        }

        if(hiddenAt == null){
            throw new CommentModerationConflictException(
                    "블라인드 처리되지 않은 댓글입니다."
            );
        }

        this.hiddenAt = null;
        this.hiddenByMemberId = null;
        this.hiddenReason = null;
    }

    // 댓글 내용 검증
    private static void validateContent(String content){

        if(content == null
                || content.isBlank()
                || content.length() > 1000){

            throw new IllegalArgumentException(
                    "댓글 내용은 1~1000자이며 공백만 입력할 수 없습니다."
            );
        }
    }
}
