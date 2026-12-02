package com.study.studycommunity.application.service;

import com.study.studycommunity.application.domain.Application;
import com.study.studycommunity.application.domain.ApplicationAction;
import com.study.studycommunity.application.domain.ApplicationStatus;
import com.study.studycommunity.application.dto.ApplicationDecisionResponse;
import com.study.studycommunity.application.exception.ApplicationAccessDeniedException;
import com.study.studycommunity.application.exception.ApplicationNotFoundException;
import com.study.studycommunity.application.repository.ApplicationRepository;
import com.study.studycommunity.member.domain.Member;
import com.study.studycommunity.member.repository.MemberRepository;
import com.study.studycommunity.study.exception.StudyNotFoundException;
import com.study.studycommunity.study.repository.StudyRepository;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ApplicationCancellationService {

    private final ApplicationRepository applicationRepository;
    private final MemberRepository memberRepository;
    private final StudyRepository studyRepository;
    private final ApplicationStatusHistoryRecorder historyRecorder;
    private final EntityManager entityManager;

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ApplicationDecisionResponse cancel(
            String loginId,
            Long applicationId
    ){

        // 현재 로그인한 회원 조회
        Member member = memberRepository.findByLoginId(loginId)
                .orElseThrow(() ->
                        new AuthenticationCredentialsNotFoundException(
                                "인증된 회원을 찾을 수 없습니다."
                        )
                );

        // 취소 대상 신청 조회
        Application application = applicationRepository.findById(applicationId)
                .orElseThrow(ApplicationNotFoundException::new);

        // 신청자 본인 확인
        if(!application.getMember().getId().equals(member.getId())){
            throw new ApplicationAccessDeniedException();
        }

        // 해당 신청의 Study 행에 비관적 락 획득
        studyRepository.findByIdForUpdateIncludingDeleted(
                application.getStudy().getId()
        )
                .orElseThrow(StudyNotFoundException::new);

        // 락 획득 후 최신 Application 상태 재조회
        entityManager.refresh(application);

        ApplicationStatus before = application.getStatus();

        // 취소 가능 상태 검증 및 취소
        application.cancel();

        historyRecorder.record(
                application,
                before,
                ApplicationAction.CANCEL,
                member.getId()
        );

        // 변경 상태 DB 반영
        applicationRepository.flush();

        // 응답 DTO 반환
        return ApplicationDecisionResponse.from(application);
    }
}
