package com.study.studycommunity.application.dto;

import com.study.studycommunity.application.domain.ApplicationAction;
import com.study.studycommunity.application.domain.ApplicationStatus;
import com.study.studycommunity.application.domain.ApplicationStatusHistory;

import java.time.LocalDateTime;

// 신청 이력 조회 DTO
public record ApplicationStatusHistoryResponse(

        Long historyId,
        Long applicationId,
        Long actorMemberId,
        ApplicationAction action,
        ApplicationStatus fromStatus,
        ApplicationStatus toStatus,
        LocalDateTime changedAt
) {

    public static ApplicationStatusHistoryResponse from(
            ApplicationStatusHistory history
    ){

        return new ApplicationStatusHistoryResponse(
                history.getId(),
                history.getApplicationId(),
                history.getActorMemberId(),
                history.getAction(),
                history.getFromStatus(),
                history.getToStatus(),
                history.getChangedAt()
        );
    }
}
