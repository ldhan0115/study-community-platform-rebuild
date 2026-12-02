package com.study.studycommunity.application.service;

import com.study.studycommunity.application.domain.Application;
import com.study.studycommunity.application.domain.ApplicationAction;
import com.study.studycommunity.application.domain.ApplicationStatus;
import com.study.studycommunity.application.domain.ApplicationStatusHistory;
import com.study.studycommunity.application.repository.ApplicationStatusHistoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ApplicationStatusHistoryRecorder {

    private final ApplicationStatusHistoryRepository historyRepository;

    // 이력 저장시 공통 사용
    // 기존 진행 중인 트랜잭션 필수 -> 따로 호출 시 예외 발생
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(
            Application application,
            ApplicationStatus fromStatus,
            ApplicationAction action,
            Long actorMemberId
    ){

        ApplicationStatus toStatus = application.getStatus();

        ApplicationStatus expectedStatus = switch(action){
            case APPROVE -> ApplicationStatus.APPROVED;
            case REJECT -> ApplicationStatus.REJECTED;
            case CANCEL -> ApplicationStatus.CANCELLED;
            case REAPPLY -> ApplicationStatus.PENDING;
        };

        if(toStatus != expectedStatus || fromStatus == toStatus){
            throw new IllegalStateException(
                    "상태 변경 작업과 이력 정보가 일치하지 않습니다."
            );
        }

        ApplicationStatusHistory history = ApplicationStatusHistory.of(
                application.getId(),
                actorMemberId,
                action,
                fromStatus,
                toStatus
        );

        historyRepository.save(history);
    }

}
