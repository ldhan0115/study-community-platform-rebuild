package com.study.studycommunity.application.service;

import com.study.studycommunity.application.domain.Application;
import com.study.studycommunity.application.domain.ApplicationStatus;
import com.study.studycommunity.application.exception.StudyCapacityExceededException;
import com.study.studycommunity.application.repository.ApplicationRepository;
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
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
public class ApplicationCancellationConcurrencyTest {

    private static final String PASSWORD = "Password123!";

    @Autowired
    private ApplicationCancellationService cancellationService;

    @Autowired
    private ApplicationDecisionService decisionService;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private StudyRepository studyRepository;

    @Autowired
    private ApplicationRepository applicationRepository;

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
            Member applicantA = createMember();
            Member applicantB = createMember();

            Study study = studyRepository.saveAndFlush(
                    Study.create(
                            owner,
                            "승인 취소 동시성 테스트",
                            "모집 정원 1명",
                            StudyMethod.ONLINE,
                            null,
                            1
                    )
            );

            Application first = applicationRepository.saveAndFlush(
                    Application.create(
                            applicantA,
                            study,
                            "첫 번째 신청"
                    )
            );

            // 첫 번째 신청 미리 승인
            first.approve();
            applicationRepository.flush();

            Application second = applicationRepository.saveAndFlush(
                    Application.create(
                            applicantB,
                            study,
                            "두 번째 신청"
                    )
            );

            return new Fixture(
                    study.getId(),
                    first.getId(),
                    second.getId(),
                    owner.getId(),
                    applicantA.getId(),
                    applicantB.getId(),
                    owner.getLoginId(),
                    applicantA.getLoginId()
            );
        });
    }

    @AfterEach
    void tearDown(){

        if(fixture == null){
            return;
        }

        transactionTemplate.executeWithoutResult(status -> {

            jdbcTemplate.update(
                    "DELETE FROM application_status_history WHERE application_id IN (?, ?)",
                    fixture.firstApplicationId(),
                    fixture.secondApplicationId()
            );

            jdbcTemplate.update(
                    "DELETE FROM application WHERE study_id = ?",
                    fixture.studyId()
            );

            jdbcTemplate.update(
                    "DELETE FROM study WHERE study_id = ?",
                    fixture.studyId()
            );

            jdbcTemplate.update(
                    """
                        DELETE FROM member
                        WHERE member_id IN (?, ?, ?)
                        """,
                    fixture.ownerId(),
                    fixture.applicantAId(),
                    fixture.applicantBId()
            );
        });
    }

    // 신청 승인과 취소가 동시에 이뤄질 때 모집 인원의 유효성 유지 테스트
    @Test
    void concurrentCancellationAndApprovalKeepCapacityConsistent() throws Exception {

        ExecutorService executor = Executors.newFixedThreadPool(2);

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        try{

            // 신청 A 취소
            Callable<String> cancelTask = () -> {

                awaitStart(ready, start);

                cancellationService.cancel(
                        fixture.applicantALoginId(),
                        fixture.firstApplicationId()
                );

                return "CANCELLED";
            };

            // 신청 B 승인
            Callable<String> approveTask = () -> {

                awaitStart(ready, start);

                try{

                    decisionService.approve(
                            fixture.ownerLoginId(),
                            fixture.secondApplicationId()
                    );

                    return "APPROVED";
                }catch (StudyCapacityExceededException exception){

                    return "CAPACITY_EXCEEDED";
                }
            };

            Future<String> cancelFuture = executor.submit(cancelTask);
            Future<String> approveFuture = executor.submit(approveTask);

            // 두 작업이 준비될 때까지 대기
            assertThat(
                    ready.await(5, TimeUnit.SECONDS)
            ) .isTrue();

            // 두 작업에 출발 신호 전달
            start.countDown();

            String cancelResult = cancelFuture.get(15, TimeUnit.SECONDS);

            String approveResult = approveFuture.get(15, TimeUnit.SECONDS);

            // 신청 A는 반드시 취소 성공
            assertThat(cancelResult).isEqualTo("CANCELLED");

            // B는 승인되거나 정원 초과로 거절
            assertThat(approveResult).isIn("APPROVED", "CAPACITY_EXCEEDED");

            Application actualA = applicationRepository
                    .findById(fixture.firstApplicationId())
                    .orElseThrow();

            Application actualB = applicationRepository
                    .findById(fixture.secondApplicationId())
                    .orElseThrow();

            assertThat(actualA.getStatus())
                    .isEqualTo(ApplicationStatus.CANCELLED);

            ApplicationStatus expectedB =
                    "APPROVED".equals(approveResult)
                    ? ApplicationStatus.APPROVED
                            : ApplicationStatus.PENDING;

            assertThat(actualB.getStatus()).isEqualTo(expectedB);

            long approvedCount =
                    applicationRepository.countByStudy_IdAndStatus(
                            fixture.studyId(),
                            ApplicationStatus.APPROVED
                    );

            // 실제 결과에 따라 승인 인원이 달라짐
            long expectedCount = "APPROVED".equals(approveResult) ? 1L : 0L;

            assertThat(approvedCount).isEqualTo(expectedCount);

            // 어떤 순서로 처리되더라도 정원 1명 이하
            assertThat(approvedCount)
                    .isLessThanOrEqualTo(1L);

        }finally {

            start.countDown();
            executor.shutdown();
        }
    }

    private void awaitStart(
            CountDownLatch ready,
            CountDownLatch start
    ) throws InterruptedException {

        ready.countDown();

        if(!start.await(5, TimeUnit.SECONDS)){
            throw new IllegalStateException(
                    "동시성 테스트 시작 신호를 받지 못했습니다."
            );
        }
    }

    private Member createMember() {

        String loginId = "mem" + UUID.randomUUID()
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
            Long firstApplicationId,
            Long secondApplicationId,
            Long ownerId,
            Long applicantAId,
            Long applicantBId,
            String ownerLoginId,
            String applicantALoginId
    ) {
    }
}
