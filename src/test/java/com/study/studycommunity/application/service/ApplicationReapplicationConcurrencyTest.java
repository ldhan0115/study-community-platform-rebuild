package com.study.studycommunity.application.service;

import com.study.studycommunity.application.domain.Application;
import com.study.studycommunity.application.domain.ApplicationStatus;
import com.study.studycommunity.application.exception.InvalidApplicationStatusException;
import com.study.studycommunity.application.repository.ApplicationRepository;
import com.study.studycommunity.application.repository.ApplicationStatusHistoryRepository;
import com.study.studycommunity.member.domain.Member;
import com.study.studycommunity.member.repository.MemberRepository;
import com.study.studycommunity.study.domain.Study;
import com.study.studycommunity.study.domain.StudyMethod;
import com.study.studycommunity.study.repository.StudyRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
public class ApplicationReapplicationConcurrencyTest {

    private static final String PASSWORD = "Password123!";

    @Autowired
    private ApplicationReapplicationService reapplicationService;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private StudyRepository studyRepository;

    @Autowired
    private ApplicationRepository applicationRepository;

    @Autowired
    private ApplicationStatusHistoryRepository historyRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Fixture fixture;

    @BeforeEach
    void setUp(){

        fixture = transactionTemplate.execute(status -> {

            Member owner = createMember();
            Member applicant = createMember();

            Study study = studyRepository.saveAndFlush(
                    Study.create(
                            owner,
                            "동시 재신청 테스트",
                            "중복 재신청 방지",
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

            // 테스트 시작 상태 = CANCELLED
            application.cancel();
            applicationRepository.flush();

            return new Fixture(
                    study.getId(),
                    application.getId(),
                    owner.getId(),
                    applicant.getId(),
                    applicant.getLoginId()
            );
        });
    }

    @AfterEach
    void tearDown() {

        if (fixture == null) {
            return;
        }

        // 이번 테스트에서 생성한 데이터만 삭제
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

        // 삭제 트랜잭션 커밋 후 데이터가 남았는지 확인
        Integer remainingApplications = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM application WHERE application_id = ?",
                Integer.class,
                fixture.applicationId()
        );

        Integer remainingStudies = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM study WHERE study_id = ?",
                Integer.class,
                fixture.studyId()
        );

        assertThat(remainingApplications).isZero();
        assertThat(remainingStudies).isZero();
    }


    // 재신청을 동시에 중복으로 했을 시 하나만 성공하는지 테스트
    @Test
    void concurrentReapplicationsAllowOnlyOneSuccess()
            throws Exception{

        ExecutorService executor = Executors.newFixedThreadPool(2);

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        try{

            Callable<String> firstTask = () ->
                    reapplyConcurrently(ready, start);

            Callable<String> secondTask = () ->
                    reapplyConcurrently(ready, start);

            Future<String> firstResult = executor.submit(firstTask);
            Future<String> secondResult = executor.submit(secondTask);

            assertThat(
                    ready.await(5, TimeUnit.SECONDS)
            ).isTrue();

            start.countDown();

            String resultA = firstResult.get(15, TimeUnit.SECONDS);
            String resultB = secondResult.get(15, TimeUnit.SECONDS);

            // 둘 중 하나만 성공해야 함
            assertThat(List.of(resultA, resultB))
                    .containsExactlyInAnyOrder(
                            "REAPPLIED",
                            "ALREADY_ACTIVE"
                    );

            // 실제 DB 상태 검증
            Application actual = applicationRepository
                    .findById(fixture.applicationId())
                    .orElseThrow();

            assertThat(actual.getStatus())
                    .isEqualTo(ApplicationStatus.PENDING);

            // 같은 회원의 신청 행은 정확히 하나
            Integer rowCount = jdbcTemplate.queryForObject(
                    """
                    SELECT COUNT(*)
                    FROM application
                    WHERE study_id = ?
                      AND member_id = ?
                    """,
                    Integer.class,
                    fixture.studyId(),
                    fixture.applicantId()
            );

            long historyCount = historyRepository.countByApplicationId(
                    fixture.applicationId()
            );
            
            assertThat(historyCount).isEqualTo(1L);

            assertThat(rowCount).isEqualTo(1);

        } finally {

            start.countDown();
            executor.shutdown();
        }

    }

    private String reapplyConcurrently(
            CountDownLatch ready,
            CountDownLatch start
    ) throws InterruptedException {

        ready.countDown();

        if(!start.await(5, TimeUnit.SECONDS)){
            throw new IllegalStateException(
                    "재신청 테스트 시작 신호를 받지 못했습니다."
            );
        }

        try{

            reapplicationService.reapply(
                    fixture.applicantLoginId(),
                    fixture.applicationId
            );

            return "REAPPLIED";
        }catch (InvalidApplicationStatusException exception){

            return "ALREADY_ACTIVE";
        }
    }

    private Member createMember() {

        String loginId = "mem_" + UUID.randomUUID()
                .toString()
                .replace("-", "")
                .substring(0, 16);

        return memberRepository.saveAndFlush(
                Member.create(
                        loginId,
                        passwordEncoder.encode(PASSWORD),
                        loginId + "@test.com",
                        loginId
                )
        );
    }


    private record Fixture(
            Long studyId,
            Long applicationId,
            Long ownerId,
            Long applicantId,
            String applicantLoginId
    ) {
    }
}
