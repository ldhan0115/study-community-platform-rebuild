package com.study.studycommunity.application.dto;

import com.study.studycommunity.application.domain.Application;
import com.study.studycommunity.application.domain.ApplicationStatus;

import java.time.LocalDateTime;

// 신청 승인/거절 응답 DTO
public record ApplicationDecisionResponse(

        Long applicationId,
        Long studyId,
        Long memberId,
        ApplicationStatus status,
        LocalDateTime updatedAt
) {

    public static ApplicationDecisionResponse from(
            Application application
    ) {

        return new ApplicationDecisionResponse(
                application.getId(),
                application.getStudy().getId(),
                application.getMember().getId(),
                application.getStatus(),
                application.getUpdatedAt()
        );
    }
}
