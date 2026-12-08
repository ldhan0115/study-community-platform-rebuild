package com.study.studycommunity.global.exception;

import com.study.studycommunity.application.exception.*;
import com.study.studycommunity.comment.exception.*;
import com.study.studycommunity.member.exception.DuplicateMemberException;
import com.study.studycommunity.member.exception.InvalidMemberPasswordException;
import com.study.studycommunity.member.exception.MemberAccessDeniedException;
import com.study.studycommunity.study.exception.InvalidStudyException;
import com.study.studycommunity.study.exception.InvalidStudySearchException;
import com.study.studycommunity.study.exception.StudyAccessDeniedException;
import com.study.studycommunity.study.exception.StudyNotFoundException;
import jakarta.persistence.OptimisticLockException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
public class GlobalExceptionHandler {

    // Bean Validation 실패 처리
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<ProblemDetail> handleValidationException(
            MethodArgumentNotValidException exception
    ){

        FieldError fieldError = exception.getBindingResult().getFieldError();

        String message = fieldError != null
                ? fieldError.getDefaultMessage()
                : "잘못된 요청입니다.";

        String field = fieldError != null
                ? fieldError.getField()
                : null;

        return createErrorResponse(
                HttpStatus.BAD_REQUEST,
                "INVALID_INPUT",
                message,
                field
        );
    }

    // 회원 정보 중복 처리
    @ExceptionHandler(DuplicateMemberException.class)
    public ResponseEntity<ProblemDetail> handleDuplicateMember(
            DuplicateMemberException exception
    ){
        return createErrorResponse(
                HttpStatus.CONFLICT,
                "MEMBER_DUPLICATE",
                exception.getMessage(),
                exception.getField()
        );
    }

    // 비밀번호 정책 위반 처리
    @ExceptionHandler(InvalidMemberPasswordException.class)
    public ResponseEntity<ProblemDetail> handleInvalidPassword(
            InvalidMemberPasswordException exception
    ){

        return createErrorResponse(
                HttpStatus.BAD_REQUEST,
                "INVALID_PASSWORD",
                exception.getMessage(),
                exception.getField()
        );
    }

    // 다른 회원의 정보에 접근하려할 때 차단 처리
    @ExceptionHandler(MemberAccessDeniedException.class)
    public ResponseEntity<ProblemDetail> handleMemberAccessDenied(
            MemberAccessDeniedException exception
    ){
        return createErrorResponse(
                HttpStatus.FORBIDDEN,
                "MEMBER_ACCESS_DENIED",
                exception.getMessage(),
                null
        );
    }

    // 스터디 개설 입력 값 검증 예외 처리
    @ExceptionHandler(InvalidStudyException.class)
    public ResponseEntity<ProblemDetail> handleInvalidStudy(
            InvalidStudyException exception
    ){

        return createErrorResponse(
                HttpStatus.BAD_REQUEST,
                "INVALID_STUDY",
                exception.getMessage(),
                exception.getField()
        );
    }

    // JSON 변환 오류 처리
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ProblemDetail> handleInvalidJson(
            HttpMessageNotReadableException exception
    ){

        return createErrorResponse(
                HttpStatus.BAD_REQUEST,
                "INVALID_JSON",
                "요청 본문의 형식 또는 값이 올바르지 않습니다.",
                null
        );
    }

    // 존재하지 않는 스터디 조회 시 처리
    @ExceptionHandler(StudyNotFoundException.class)
    public ResponseEntity<ProblemDetail> handleStudyNotFound(
            StudyNotFoundException exception
    ){

        return createErrorResponse(
                HttpStatus.NOT_FOUND,
                "STUDY_NOT_FOUND",
                exception.getMessage(),
                null
        );

    }

    // 잘못된 URL 변수 처리
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ProblemDetail> handleTypeMismatch(
            MethodArgumentTypeMismatchException exception
    ){

        return createErrorResponse(
                HttpStatus.BAD_REQUEST,
                "INVALID_INPUT",
                "요청 값의 형식이 올바르지 않습니다.",
                exception.getName()
        );
    }

    // 잘못된 스터디 검색 요청 처리
    @ExceptionHandler(InvalidStudySearchException.class)
    public ResponseEntity<ProblemDetail> handleInvalidStudySearch(
            InvalidStudySearchException exception
    ){
        return createErrorResponse(
                HttpStatus.BAD_REQUEST,
                "INVALID_INPUT",
                exception.getMessage(),
                exception.getField()
        );
    }

    // 권한 없는 스터디 접근에 처리
    @ExceptionHandler(StudyAccessDeniedException.class)
    public ResponseEntity<ProblemDetail> handleStudyAccessDenied(
            StudyAccessDeniedException exception
    ){

        return createErrorResponse(
                HttpStatus.FORBIDDEN,
                "STUDY_ACCESS_DENIED",
                exception.getMessage(),
                null
        );
    }

    // 자신의 스터디에 신청할 경우 처리
    @ExceptionHandler(OwnStudyApplicationException.class)
    public ResponseEntity<ProblemDetail> handleOwnStudyApplication(
            OwnStudyApplicationException exception
    ){

        return createErrorResponse(
                HttpStatus.FORBIDDEN,
                "OWN_STUDY_APPLICATION",
                exception.getMessage(),
                null
        );
    }

    // 모집 마감인 스터디에 신청할 경우 처리
    @ExceptionHandler(StudyNotOpenException.class)
    public ResponseEntity<ProblemDetail> handleStudyNotOpen(
            StudyNotOpenException exception
    ) {

        return createErrorResponse(
                HttpStatus.CONFLICT,
                "STUDY_NOT_OPEN",
                exception.getMessage(),
                null
        );
    }

    // 같은 스터디에 중복 신청할 경우 처리
    @ExceptionHandler(DuplicateApplicationException.class)
    public ResponseEntity<ProblemDetail> handleDuplicateApplication(
            DuplicateApplicationException exception
    ) {

        return createErrorResponse(
                HttpStatus.CONFLICT,
                "DUPLICATE_APPLICATION",
                exception.getMessage(),
                null
        );
    }

    // 잘못된 조회 조건 처리
    @ExceptionHandler(InvalidApplicationQueryException.class)
    public ResponseEntity<ProblemDetail> handleInvalidApplicationQuery(
            InvalidApplicationQueryException exception
    ){

        return createErrorResponse(
                HttpStatus.BAD_REQUEST,
                "INVALID_APPLICATION_QUERY",
                exception.getMessage(),
                null
        );
    }

    // 신청이 존재하지 않을 시 처리
    @ExceptionHandler(ApplicationNotFoundException.class)
    public ResponseEntity<ProblemDetail> handleApplicationNotFound(
            ApplicationNotFoundException exception
    ){

        return createErrorResponse(
                HttpStatus.NOT_FOUND,
                "APPLICATION_NOT_FOUND",
                exception.getMessage(),
                null
        );
    }

    // 이미 처리된 신청인 경우 처리
    @ExceptionHandler(InvalidApplicationStatusException.class)
    public ResponseEntity<ProblemDetail> handleInvalidApplicationStatus(
            InvalidApplicationStatusException exception
    ){

        return createErrorResponse(
                HttpStatus.CONFLICT,
                "INVALID_APPLICATION_STATUS",
                exception.getMessage(),
                null
        );
    }

    // 모집 정원 초과된 경우 처리
    @ExceptionHandler(StudyCapacityExceededException.class)
    public ResponseEntity<ProblemDetail> handleStudyCapacityExceeded(
            StudyCapacityExceededException exception
    ) {

        return createErrorResponse(
                HttpStatus.CONFLICT,
                "STUDY_CAPACITY_EXCEEDED",
                exception.getMessage(),
                null
        );
    }

    // 다른 회원이 참가 신청을 취소할 시 처리
    @ExceptionHandler(ApplicationAccessDeniedException.class)
    public ResponseEntity<ProblemDetail> handleApplicationAccessDenied(
            ApplicationAccessDeniedException exception
    ){

        return createErrorResponse(
                HttpStatus.FORBIDDEN,
                "APPLICATION_ACCESS_DENIED",
                exception.getMessage(),
                null
        );
    }

    // 권한 없는 신청 이력 조회 시 처리
    @ExceptionHandler(ApplicationHistoryAccessDeniedException.class)
    public ResponseEntity<ProblemDetail> handleApplicationHistoryAccessDenied(
            ApplicationHistoryAccessDeniedException exception
    ){

        return createErrorResponse(
                HttpStatus.FORBIDDEN,
                "APPLICATION_HISTORY_ACCESS_DENIED",
                exception.getMessage(),
                null
        );
    }

    // 존재하지 않는 댓글 조회 시 처리
    @ExceptionHandler(CommentNotFoundException.class)
    public ResponseEntity<ProblemDetail> handleCommentNotFound(
            CommentNotFoundException exception
    ){

        return createErrorResponse(
                HttpStatus.NOT_FOUND,
                "COMMENT_NOT_FOUND",
                exception.getMessage(),
                null
        );
    }

    // 권한 없는 댓글에 접근 시 처리
    @ExceptionHandler(CommentAccessDeniedException.class)
    public ResponseEntity<ProblemDetail> handleCommentAccessDenied(
            CommentAccessDeniedException exception
    ){

        return createErrorResponse(
                HttpStatus.FORBIDDEN,
                "COMMENT_ACCESS_DENIED",
                exception.getMessage(),
                null
        );
    }

    // 댓글 수정/삭제 시 충돌 처리 -> Service에서 감지
    @ExceptionHandler(CommentVersionConflictException.class)
    public ResponseEntity<ProblemDetail> handleCommentVersionConflict(
            CommentVersionConflictException exception
    ){

        return createErrorResponse(
                HttpStatus.CONFLICT,
                "COMMENT_VERSION_CONFLICT",
                exception.getMessage(),
                null
        );
    }

    // Hibernate가 감지한 댓글 충돌 처리
    @ExceptionHandler({
            OptimisticLockingFailureException.class,
            OptimisticLockException.class
    })
    public ResponseEntity<ProblemDetail> handleOptimisticLockConflict(
            Exception exception
    ){

        return createErrorResponse(
                HttpStatus.CONFLICT,
                "OPTIMISTIC_LOCK_CONFLICT",
                "다른 요청이 데이터를 먼저 변경했습니다. 최신 상태를 조회해주세요.",
                null
        );
    }

    // 일반 회원이 관리자 권한이 데이터 접근 시 처리
    @ExceptionHandler(AdminAccessDeniedException.class)
    public ResponseEntity<ProblemDetail> handleAdminAccessDenied(
            AdminAccessDeniedException exception
    ){

        return createErrorResponse(
                HttpStatus.FORBIDDEN,
                "ADMIN_ACCESS_DENIED",
                exception.getMessage(),
                null
        );
    }

    // 댓글 블라인드 상태 충돌 시 처리
    @ExceptionHandler(CommentModerationConflictException.class)
    public ResponseEntity<ProblemDetail> handleModerationConflict(
            CommentModerationConflictException exception
    ){

        return createErrorResponse(
                HttpStatus.CONFLICT,
                "COMMENT_MODERATION_CONFLICT",
                exception.getMessage(),
                null
        );
    }

    // HTTP 응답 객체 생성하는 중복 로직
    private ResponseEntity<ProblemDetail> createErrorResponse(
            HttpStatus status,
            String code,
            String message,
            String field
    ){

        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, message);

        problem.setTitle("Request failed");
        problem.setProperty("code", code);

        if(field != null){
            problem.setProperty("field", field);
        }

        return ResponseEntity
                .status(status)
                .body(problem);
    }

}
