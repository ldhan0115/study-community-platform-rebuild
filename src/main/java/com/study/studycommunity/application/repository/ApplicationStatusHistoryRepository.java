package com.study.studycommunity.application.repository;

import com.study.studycommunity.application.domain.ApplicationStatusHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ApplicationStatusHistoryRepository
        extends JpaRepository<ApplicationStatusHistory, Long> {

    // 특정 신청의 이력을 시간으로 조회
    List<ApplicationStatusHistory>
            findByApplicationIdOrderByChangedAtAscIdAsc(
                    Long applicationId
    );

    long countByApplicationId(Long applicationId);
}
