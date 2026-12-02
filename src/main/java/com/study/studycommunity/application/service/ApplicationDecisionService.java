package com.study.studycommunity.application.service;

import com.study.studycommunity.application.domain.Application;
import com.study.studycommunity.application.domain.ApplicationAction;
import com.study.studycommunity.application.domain.ApplicationStatus;
import com.study.studycommunity.application.dto.ApplicationDecisionResponse;
import com.study.studycommunity.application.exception.ApplicationNotFoundException;
import com.study.studycommunity.application.exception.InvalidApplicationStatusException;
import com.study.studycommunity.application.exception.StudyCapacityExceededException;
import com.study.studycommunity.application.exception.StudyNotOpenException;
import com.study.studycommunity.application.repository.ApplicationRepository;
import com.study.studycommunity.member.domain.Member;
import com.study.studycommunity.member.repository.MemberRepository;
import com.study.studycommunity.study.domain.Study;
import com.study.studycommunity.study.domain.StudyStatus;
import com.study.studycommunity.study.exception.StudyAccessDeniedException;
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
public class ApplicationDecisionService {

    private final ApplicationRepository applicationRepository;
    private final StudyRepository studyRepository;
    private final MemberRepository memberRepository;
    private final ApplicationStatusHistoryRecorder historyRecorder;
    private final EntityManager entityManager;

    // 신청 승인
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ApplicationDecisionResponse approve(
            String loginId,
            Long applicationId
    ){

        // 신청 조회 + Study 잠금 + 개설자 권한 검증
        DecisionTarget target = loadForDecision(
                loginId,
                applicationId
        );

        Application application = target.application();

        // 변경 전 상태 저장
        ApplicationStatus before = application.getStatus();

        Study study = target.study();

        // PENDING 상태 검증
        validatePending(application);

        // 모집 상태 확인
        if(study.getStatus() != StudyStatus.OPEN){
            throw new StudyNotOpenException("모집 중인 스터디에만 참가 신청할 수 있습니다.");
        }

        // 현재 승인된 인원 조회
        long approvedCount = applicationRepository.countByStudy_IdAndStatus(
                study.getId(),
                ApplicationStatus.APPROVED
        );

        // 모집 정원 확인
        if(approvedCount >= study.getCapacity()){
            throw new StudyCapacityExceededException();
        }

        // 신청 승인
        application.approve();

        // 승인 이력 기록
        historyRecorder.record(
                application,
                before,
                ApplicationAction.APPROVE,
                target.actorMemberId()
        );

        // SQL 반영 및 변경 시각 갱신
        applicationRepository.flush();

        // 응답 반환
        return ApplicationDecisionResponse.from(application);
    }

    // 신청 거절
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ApplicationDecisionResponse reject(
            String loginId,
            Long applicationId
    ){

        DecisionTarget target = loadForDecision(
                loginId,
                applicationId
        );

        Application application = target.application();

        ApplicationStatus before = application.getStatus();

        validatePending(application);

        // 신청 거절
        application.reject();

        historyRecorder.record(
                application,
                before,
                ApplicationAction.REJECT,
                target.actorMemberId()
        );

        applicationRepository.flush();

        return ApplicationDecisionResponse.from(application);

    }


    private DecisionTarget loadForDecision(
            String loginId,
            Long applicationId
    ){

        // 대상 신청 조회
        Application application = applicationRepository.findById(applicationId)
                .orElseThrow(ApplicationNotFoundException::new);

        // 해당 스터디의 행 잠금 획득
        Study study = studyRepository.findActiveByIdForUpdate(
                application.getStudy().getId())
                .orElseThrow(StudyNotFoundException::new);

        // 로그인한 회원 조회
        Member member = memberRepository.findByLoginId(loginId)
                .orElseThrow(() ->
                        new AuthenticationCredentialsNotFoundException(
                                "인증된 회원을 찾을 수 없습니다."
                        )
                );

        if(!study.getMember().getId().equals(member.getId())) {
            throw new StudyAccessDeniedException(
                    "스터디 개설자만 참가 신청을 처리할 수 있습니다."
            );
        }

        // Study 락 획득 후 신청 상태를 다시 조회
        entityManager.refresh(application);

        return new DecisionTarget(study, application, member.getId());
    }

    private void validatePending(Application application){

        if(application.getStatus() != ApplicationStatus.PENDING){
            throw new InvalidApplicationStatusException(
                    "대기 중인 참가 신청만 처리할 수 있습니다."
            );
        }
    }

    private record DecisionTarget(
            Study study,
            Application application,
            Long actorMemberId
    ){
    }
}
