package com.study.studycommunity.comment.service;

import com.study.studycommunity.comment.domain.Comment;
import com.study.studycommunity.comment.dto.CommentHideRequest;
import com.study.studycommunity.comment.dto.CommentModerationPageResponse;
import com.study.studycommunity.comment.dto.CommentModerationResponse;
import com.study.studycommunity.comment.dto.CommentUnhideRequest;
import com.study.studycommunity.comment.exception.AdminAccessDeniedException;
import com.study.studycommunity.comment.exception.CommentNotFoundException;
import com.study.studycommunity.comment.exception.CommentVersionConflictException;
import com.study.studycommunity.comment.repository.CommentRepository;
import com.study.studycommunity.member.domain.Member;
import com.study.studycommunity.member.domain.MemberRole;
import com.study.studycommunity.member.repository.MemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class CommentModerationService {

    private final CommentRepository commentRepository;
    private final MemberRepository memberRepository;

    // 댓글 블라인드 처리
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CommentModerationResponse hide(
            String loginId,
            Long commentId,
            CommentHideRequest request
    ){

        // 현재 회원이 관리자 역할인지 확인
        Member admin = findAdmin(loginId);

        // 삭제되지 않은 댓글 조회
        Comment comment = findActiveComment(commentId);

        // 예전 버전의 요청인지 확인
        validateVersion(
                comment,
                request.expectedVersion()
        );

        // 블라인드 처리
        comment.hide(
                admin.getId(),
                request.reason()
        );

        commentRepository.flush();

        return CommentModerationResponse.from(comment);

    }

    // 댓글 블라인드 해제
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CommentModerationResponse unhide(
            String loginId,
            Long commentId,
            CommentUnhideRequest request
    ){

        findAdmin(loginId);

        Comment comment = findActiveComment(commentId);

        validateVersion(
                comment,
                request.expectedVersion()
        );

        comment.unhide();

        commentRepository.flush();

        return CommentModerationResponse.from(comment);
    }

    // 블라인드 댓글 목록 조회
    public CommentModerationPageResponse getHiddenComments(
            String loginId,
            int page,
            int size
    ){

        findAdmin(loginId);

        if(page < 0 || size < 1 || size > 50){
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "page는 0 이상, size는 1~50이어야 합니다."
            );
        }

        PageRequest pageable = PageRequest.of(
                page,
                size,
                Sort.by(
                        Sort.Order.desc("hiddenAt"),
                        Sort.Order.desc("id")
                )
        );

        Page<Comment> result = commentRepository.findHiddenComments(pageable);

        return CommentModerationPageResponse.from(result);
    }


    // ---------------------------
    // 공통 검증 메서드
    // ---------------------------

    private Member findAdmin(String loginId){

        Member member = memberRepository.findByLoginId(loginId)
                .orElseThrow(AdminAccessDeniedException::new);

        if(member.getRole() != MemberRole.ADMIN){
            throw new AdminAccessDeniedException();
        }

        return member;
    }

    private Comment findActiveComment(Long commentId){

        return commentRepository.findByIdAndDeletedAtIsNull(commentId)
                .orElseThrow(CommentNotFoundException::new);
    }

    private void validateVersion(
            Comment comment,
            long expectedVersion
    ){

        if(comment.getVersion() != expectedVersion){
            throw new CommentVersionConflictException();
        }
    }
}
