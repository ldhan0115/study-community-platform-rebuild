package com.study.studycommunity.comment.service;

import com.study.studycommunity.comment.domain.Comment;
import com.study.studycommunity.comment.dto.CommentCreateRequest;
import com.study.studycommunity.comment.dto.CommentPageResponse;
import com.study.studycommunity.comment.dto.CommentResponse;
import com.study.studycommunity.comment.dto.CommentUpdateRequest;
import com.study.studycommunity.comment.exception.CommentAccessDeniedException;
import com.study.studycommunity.comment.exception.CommentNotFoundException;
import com.study.studycommunity.comment.exception.CommentVersionConflictException;
import com.study.studycommunity.comment.repository.CommentRepository;
import com.study.studycommunity.member.domain.Member;
import com.study.studycommunity.member.repository.MemberRepository;
import com.study.studycommunity.study.domain.Study;
import com.study.studycommunity.study.exception.StudyNotFoundException;
import com.study.studycommunity.study.repository.StudyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class CommentService {

    private final CommentRepository commentRepository;
    private final StudyRepository studyRepository;
    private final MemberRepository memberRepository;

    // 댓글 작성
    @Transactional
    public CommentResponse create(
            String loginId,
            Long studyId,
            CommentCreateRequest request
    ){

        Study study = findActiveStudy(studyId);
        Member member = findMember(loginId);

        Comment comment = Comment.create(
                study,
                member,
                request.content()
        );

        Comment saved = commentRepository.saveAndFlush(comment);

        return CommentResponse.from(saved);
    }

    // 댓글 목록 조회
    public CommentPageResponse getComments(
            Long studyId,
            int page,
            int size
    ){

        // 스터디가 존재하는지 확인
        findActiveStudy(studyId);

        // page 요청 값 검증
        if(page < 0){
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "page는 0 이상이어야 합니다."
            );
        }

        if(size < 1 || size > 50){
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "size는 1 이상 50 이하여야 합니다."
            );
        }

        // 댓글 최신순 정렬 설정
        Sort sorting = Sort.by(
                Sort.Order.desc("createdAt"),
                Sort.Order.desc("id")
        );

        PageRequest pageable = PageRequest.of(
                page,
                size,
                sorting
        );

        Page<Comment> comments = commentRepository.findPageByStudyId(
                studyId,
                pageable
        );

        return CommentPageResponse.from(comments);
    }

    // 댓글 수정
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CommentResponse update(
            String loginId,
            Long studyId,
            Long commentId,
            CommentUpdateRequest request
    ) {

        findActiveStudy(studyId);
        Member member = findMember(loginId);

        Comment comment = findActiveComment(
                commentId,
                studyId
        );

        // 댓글 작성자 검증
        validateAuthor(comment, member);

        // 버전 확인
        validateVersion(
                comment,
                request.expectedVersion()
        );

        // 댓글 수정
        comment.update(request.content());

        commentRepository.flush();

        return CommentResponse.from(comment);

    }

    // 댓글 삭제
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void delete(
            String loginId,
            Long studyId,
            Long commentId,
            long expectedVersion
    ){

        findActiveStudy(studyId);
        Member member = findMember(loginId);
        Comment comment = findActiveComment(commentId, studyId);

        validateAuthor(comment, member);

        validateVersion(
                comment,
                expectedVersion
        );

        // 댓글 논리 삭제
        comment.delete();
        commentRepository.flush();
    }

    // -----------------------
    // 공통 비즈니스 검증
    // -----------------------


    // 삭제되지 않은 스터디 조회 => 회원과 함께
    private Study findActiveStudy(Long studyId){

        return studyRepository.findDetailById(studyId)
                .orElseThrow(StudyNotFoundException::new);
    }

    private Member findMember(String loginId){

        return memberRepository.findByLoginId(loginId)
                .orElseThrow(() ->
                        new AuthenticationCredentialsNotFoundException(
                                "인증된 회원을 찾을 수 없습니다."
                        )
                );
    }

    private Comment findActiveComment(
            Long commentId,
            Long studyId
    ){

        return commentRepository
                .findByIdAndStudy_IdAndDeletedAtIsNull(
                        commentId,
                        studyId
                )
                .orElseThrow(CommentNotFoundException::new);
    }

    private void validateAuthor(
            Comment comment,
            Member member
    ){

        if(!comment.getMember().getId().equals(member.getId())){
            throw new CommentAccessDeniedException();
        }
    }

    private void validateVersion(
            Comment comment,
            long expectedVersion
    ){

        if(expectedVersion < 0){
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "댓글 버전은 0 이상이어야 합니다."
            );
        }

        if(comment.getVersion() != expectedVersion){
            throw new CommentVersionConflictException();
        }
    }

}
