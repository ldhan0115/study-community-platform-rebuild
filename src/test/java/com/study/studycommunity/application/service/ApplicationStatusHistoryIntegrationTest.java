package com.study.studycommunity.application.service;

import com.study.studycommunity.application.domain.Application;
import com.study.studycommunity.application.domain.ApplicationAction;
import com.study.studycommunity.application.domain.ApplicationStatus;
import com.study.studycommunity.application.domain.ApplicationStatusHistory;
import com.study.studycommunity.application.repository.ApplicationRepository;
import com.study.studycommunity.application.repository.ApplicationStatusHistoryRepository;
import com.study.studycommunity.member.domain.Member;
import com.study.studycommunity.member.repository.MemberRepository;
import com.study.studycommunity.study.domain.Study;
import com.study.studycommunity.study.domain.StudyMethod;
import com.study.studycommunity.study.repository.StudyRepository;
import jakarta.transaction.Transactional;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
public class ApplicationStatusHistoryIntegrationTest {

    private static final String PASSWORD = "Password123!";

    @Autowired
    private ApplicationDecisionService decisionService;

    @Autowired
    private ApplicationCancellationService cancellationService;

    @Autowired
    private ApplicationReapplicationService reapplicationService;

    @Autowired
    private ApplicationStatusHistoryRepository historyRepository;

    @Autowired
    private ApplicationRepository applicationRepository;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private StudyRepository studyRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private Member owner;
    private Member applicant;

    private Long applicationId;

    @BeforeEach
    void setUp() {

        owner = createMember();
        applicant = createMember();

        Study study = studyRepository.saveAndFlush(
                Study.create(
                        owner,
                        "상태 이력 테스트",
                        "상태 변경 기록 검증",
                        StudyMethod.ONLINE,
                        null,
                        2
                )
        );

        Application application =
                applicationRepository.saveAndFlush(
                        Application.create(
                                applicant,
                                study,
                                "참가 신청합니다."
                        )
                );

        applicationId = application.getId();
    }

    // 모든 신청 상태 적용 테스트
    @Test
    void recordsEveryApplicationStatusChange(){

        // given
        // 최초 승인
        decisionService.approve(
                owner.getLoginId(),
                applicationId
        );

        // 승인된 신청 취소
        cancellationService.cancel(
                applicant.getLoginId(),
                applicationId
        );

        // 취소된 신청 재신청
        reapplicationService.reapply(
                applicant.getLoginId(),
                applicationId
        );

        // 재신청 거절
        decisionService.reject(
                owner.getLoginId(),
                applicationId
        );

        // when
        // 이력 조회
        List<ApplicationStatusHistory> histories = historyRepository.findByApplicationIdOrderByChangedAtAscIdAsc(
                applicationId
        );

        // then

        // 4건 저장 확인
        assertThat(histories).hasSize(4);

        // 수행 작업 확인
        assertThat(histories)
                .extracting(ApplicationStatusHistory::getAction)
                .containsExactly(
                        ApplicationAction.APPROVE,
                        ApplicationAction.CANCEL,
                        ApplicationAction.REAPPLY,
                        ApplicationAction.REJECT
                );


        // 변경 전 상태 확인
        assertThat(histories)
                .extracting(ApplicationStatusHistory::getFromStatus)
                .containsExactly(
                        ApplicationStatus.PENDING,
                        ApplicationStatus.APPROVED,
                        ApplicationStatus.CANCELLED,
                        ApplicationStatus.PENDING
                );

        // 변경 후 상태 확인
        assertThat(histories)
                .extracting(ApplicationStatusHistory::getToStatus)
                .containsExactly(
                        ApplicationStatus.APPROVED,
                        ApplicationStatus.CANCELLED,
                        ApplicationStatus.PENDING,
                        ApplicationStatus.REJECTED
                );

        // 누가 변경했는지 확인
        assertThat(histories)
                .extracting(ApplicationStatusHistory::getActorMemberId)
                .containsExactly(
                        owner.getId(),
                        applicant.getId(),
                        applicant.getId(),
                        owner.getId()
                );

        // 변경 시각 존재 여부
        assertThat(histories)
                .allSatisfy(history -> {
                    assertThat(history.getId()).isNotNull();
                    assertThat(history.getChangedAt()).isNotNull();
                });


        // Application의 최종 상태 확인
        Application actual = applicationRepository
                .findById(applicationId)
                .orElseThrow();

        assertThat(actual.getStatus())
                .isEqualTo(ApplicationStatus.REJECTED);

    }


    private Member createMember() {

        String loginId = "mem_" + UUID.randomUUID()
                .toString()
                .replace("-", "")
                .substring(0, 12);

        return memberRepository.saveAndFlush(
                Member.create(
                        loginId,
                        passwordEncoder.encode(PASSWORD),
                        loginId + "@test.com",
                        loginId
                )
        );
    }
}
