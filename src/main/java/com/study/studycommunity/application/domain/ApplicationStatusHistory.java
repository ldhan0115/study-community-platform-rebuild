package com.study.studycommunity.application.domain;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

// 신청 상태 변경 이력
@Entity
@Table(name = "application_status_history")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ApplicationStatusHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "history_id", nullable = false)
    private Long id;

    @Column(name = "application_id", nullable = false)
    private Long applicationId;

    @Column(name = "actor_member_id", nullable = false)
    private Long actorMemberId;

    @Enumerated(EnumType.STRING)
    @Column(name = "action", nullable = false, length = 20)
    private ApplicationAction action;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_status", nullable = false, length = 20)
    private ApplicationStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_status", nullable = false, length = 20)
    private ApplicationStatus toStatus;

    @CreationTimestamp
    @Column(
            name = "changed_at",
            nullable = false,
            updatable = false
    )
    private LocalDateTime changedAt;

    private ApplicationStatusHistory(
            Long applicationId,
            Long actorMemberId,
            ApplicationAction action,
            ApplicationStatus fromStatus,
            ApplicationStatus toStatus
    ) {

        this.applicationId = applicationId;
        this.actorMemberId = actorMemberId;
        this.action = action;
        this.fromStatus = fromStatus;
        this.toStatus = toStatus;
    }

    public static ApplicationStatusHistory of(
            Long applicationId,
            Long actorMemberId,
            ApplicationAction action,
            ApplicationStatus fromStatus,
            ApplicationStatus toStatus
    ){

        if(applicationId == null
                || actorMemberId == null
                || action == null
                || fromStatus == null
                || toStatus == null){

            throw new IllegalArgumentException(
                    "상태 변경 이력에 필요한 값이 누락되었습니다."
            );
        }

        if(fromStatus == toStatus){
            throw new IllegalArgumentException(
                    "변경 전후 상태는 서로 달라야 합니다."
            );
        }

        return new ApplicationStatusHistory(
                applicationId,
                actorMemberId,
                action,
                fromStatus,
                toStatus
        );
    }

}
