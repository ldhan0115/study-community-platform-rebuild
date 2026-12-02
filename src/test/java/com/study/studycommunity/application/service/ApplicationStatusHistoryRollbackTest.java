package com.study.studycommunity.application.service;

import com.study.studycommunity.application.domain.Application;
import com.study.studycommunity.application.domain.ApplicationAction;
import com.study.studycommunity.application.domain.ApplicationStatus;
import com.study.studycommunity.application.repository.ApplicationRepository;
import com.study.studycommunity.application.repository.ApplicationStatusHistoryRepository;
import com.study.studycommunity.member.domain.Member;
import com.study.studycommunity.member.repository.MemberRepository;
import com.study.studycommunity.study.domain.Study;
import com.study.studycommunity.study.domain.StudyMethod;
import com.study.studycommunity.study.repository.StudyRepository;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
public class ApplicationStatusHistoryRollbackTest {

    @Autowired
    private ApplicationStatusHistoryRecorder historyRecorder;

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

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Fixture fixture;

    @BeforeEach
    void setUp() {

        fixture = transactionTemplate.execute(status -> {

            Member owner = createMember();
            Member applicant = createMember();

            Study study = studyRepository.saveAndFlush(
                    Study.create(
                            owner,
                            "이력 롤백 테스트",
                            "트랜잭션 원자성 검증",
                            StudyMethod.ONLINE,
                            null,
                            1
                    )
            );

            Application application =
                    applicationRepository.saveAndFlush(
                            Application.create(
                                    applicant,
                                    study,
                                    "신청합니다."
                            )
                    );

            return new Fixture(
                    application.getId(),
                    study.getId(),
                    owner.getId(),
                    applicant.getId()
            );
        });
    }

    @AfterEach
    void tearDown() {

        if (fixture == null) {
            return;
        }

        transactionTemplate.executeWithoutResult(status -> {


            jdbcTemplate.update(
                    "DELETE FROM application_status_history WHERE application_id = ?",
                    fixture.applicationId()
            );

            jdbcTemplate.update(
                    "DELETE FROM application WHERE application_id = ?",
                    fixture.applicationId()
            );

            jdbcTemplate.update(
                    "DELETE FROM study WHERE study_id = ?",
                    fixture.studyId()
            );

            jdbcTemplate.update(
                    """
                    DELETE FROM member
                    WHERE member_id IN (?, ?)
                    """,
                    fixture.ownerId(),
                    fixture.applicantId()
            );
        });
    }

    // 이력 저장 실패 시 데이터 롤백 테스트
    @Test
    void rollsBackApplicationWhenHistoryRecordingFails(){

        assertThatThrownBy(() ->
                transactionTemplate.executeWithoutResult(status -> {

                    Application application = applicationRepository.findById(fixture.applicationId())
                            .orElseThrow();

                    ApplicationStatus before = application.getStatus();

                    application.approve();

                    // 상태 변경 UPDATE 먼저 DB에 flush
                    applicationRepository.flush();

                    // 변경자 ID 누락으로 이력 기록 실패 유도
                    historyRecorder.record(
                            application,
                            before,
                            ApplicationAction.APPROVE,
                            null
                    );
                })
        ).isInstanceOf(IllegalArgumentException.class);

        // 트랜잭션 롤백 뒤 DB에서 다시 조회
        Application actual = applicationRepository
                .findById(fixture.applicationId())
                .orElseThrow();

        // 승인 변경 롤백 확인
        assertThat(actual.getStatus())
                .isEqualTo(ApplicationStatus.PENDING);

        // 이력 저장 x
        assertThat(
                historyRepository.countByApplicationId(
                        fixture.applicationId
                )
        ).isZero();
    }

    private Member createMember() {

        String loginId = "mem_" + UUID.randomUUID()
                .toString()
                .replace("-", "")
                .substring(0, 12);

        return memberRepository.saveAndFlush(
                Member.create(
                        loginId,
                        passwordEncoder.encode("Password123!"),
                        loginId + "@test.com",
                        loginId
                )
        );
    }

    private record Fixture(
            Long applicationId,
            Long studyId,
            Long ownerId,
            Long applicantId
    ) {
    }
}
