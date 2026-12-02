package com.study.studycommunity.application.service;

import com.study.studycommunity.application.domain.Application;
import com.study.studycommunity.application.domain.ApplicationAction;
import com.study.studycommunity.application.domain.ApplicationStatus;
import com.study.studycommunity.application.dto.ApplicationDecisionResponse;
import com.study.studycommunity.application.exception.ApplicationAccessDeniedException;
import com.study.studycommunity.application.exception.ApplicationNotFoundException;
import com.study.studycommunity.application.exception.StudyNotOpenException;
import com.study.studycommunity.application.repository.ApplicationRepository;
import com.study.studycommunity.member.domain.Member;
import com.study.studycommunity.member.repository.MemberRepository;
import com.study.studycommunity.study.domain.Study;
import com.study.studycommunity.study.domain.StudyStatus;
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
public class ApplicationReapplicationService {

    private final ApplicationRepository applicationRepository;
    private final MemberRepository memberRepository;
    private final StudyRepository studyRepository;
    private final ApplicationStatusHistoryRecorder historyRecorder;
    private final EntityManager entityManager;

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ApplicationDecisionResponse reapply(
            String loginId,
            Long applicationId
    ){

        // 로그인한 회원 조회
        Member member = memberRepository.findByLoginId(loginId)
                .orElseThrow(() ->
                        new AuthenticationCredentialsNotFoundException(
                                "인증된 회원을 찾을 수 없습니다."
                        )
                );

        // 기존 참가 신청 조회
        Application application = applicationRepository.findById(applicationId)
                .orElseThrow(ApplicationNotFoundException::new);

        // 신청자 본인인지 확인
        if(!application.getMember().getId().equals(member.getId())){
            throw new ApplicationAccessDeniedException();
        }

        // Study 비관적 락 획득
        Study study = studyRepository.findActiveByIdForUpdate(
                application.getStudy().getId()
        ).orElseThrow(StudyNotFoundException::new);

        // 락 획득 후 DB의 최신 상태 반영
        entityManager.refresh(application);

        ApplicationStatus before = application.getStatus();

        // 모집 중인 스터디인지 확인
        if(study.getStatus() != StudyStatus.OPEN){
            throw new StudyNotOpenException(
                    "모집 중인 스터디에만 재신청할 수 있습니다."
            );
        }

        // 기존 신청에 재신청 -> PENDING으로 상태 변경
        application.reapply();

        historyRecorder.record(
                application,
                before,
                ApplicationAction.REAPPLY,
                member.getId()
        );

        applicationRepository.flush();

        return ApplicationDecisionResponse.from(application);

    }
}
