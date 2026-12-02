package com.study.studycommunity.application.service;


import com.study.studycommunity.application.domain.Application;
import com.study.studycommunity.application.domain.ApplicationStatus;
import com.study.studycommunity.application.exception.StudyCapacityExceededException;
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
public class ApplicationDecisionConcurrencyTest {

    private static final String PASSWORD = "Password123!";

    @Autowired
    private ApplicationDecisionService decisionService;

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

        // 테스트 데이터를 별도 트랜잭션에서 생성 및 커밋
        // 두 쓰레드가 테스트 데이터를 조회할 수 있도록 테스트 데이터를 만들어 커밋
        fixture = transactionTemplate.execute(status -> {

            Member owner = createMember();
            Member applicantA = createMember();
            Member applicantB = createMember();

            Study study = studyRepository.saveAndFlush(
                    Study.create(
                            owner,
                            "동시 승인 테스트 스터디",
                            "정원 초과 방지 검증",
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

            Application second = applicationRepository.saveAndFlush(
                    Application.create(
                            applicantB,
                            study,
                            "두 번째 신청"
                    )
            );

            // 테스트 데이터의 식별 정보 반환
            return new Fixture(
                    study.getId(),
                    first.getId(),
                    second.getId(),
                    owner.getId(),
                    applicantA.getId(),
                    applicantB.getId(),
                    owner.getLoginId()
            );

        });
    }

    @AfterEach
    void tearDown(){

        if(fixture == null){
            return;
        }

        // 반환 값이 필요 없는 작업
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

    // 정원 초과된 승인 차단 테스트 -> 동시성
    @Test
    void concurrentApprovalsDoNotExceedStudyCapacity() throws Exception  {

        // 2개의 쓰레드가 들어있는 풀 생성
        ExecutorService executor = Executors.newFixedThreadPool(2);

        // 쓰레드가 준비할 시간
        CountDownLatch ready = new CountDownLatch(2);

        // 작업을 실행할 신호 시간
        CountDownLatch start = new CountDownLatch(1);

        try{

            // 각 쓰레드가 진행할 작업
            Callable<String> firstTask = () ->
                    approveConcurrently(
                            fixture.firstApplicationId(),
                            ready,
                            start
                    );

            Callable<String> secondTask = () ->
                    approveConcurrently(
                            fixture.secondApplicationId(),
                            ready,
                            start
                    );

            // 각 해야할 작업을 쓰레들 풀에 제출해 쓰레드를 할당
            Future<String> firstResult = executor.submit(firstTask);

            Future<String> secondResult = executor.submit(secondTask);

            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();

            // 작업 실행 알림
            start.countDown();

            // 각 작업이 완료될 때까지 최대 15초 기다린 후 결과 문자열 반환
            String resultA = firstResult.get(15, TimeUnit.SECONDS);
            String resultB = secondResult.get(15, TimeUnit.SECONDS);

            // 하나의 쓰레드만 승인된 것 확인
            assertThat(List.of(resultA, resultB))
                    .containsExactlyInAnyOrder(
                            "APPROVED",
                            "CAPACITY_EXCEEDED"
                    );

            long approvedCount = applicationRepository.countByStudy_IdAndStatus(
                    fixture.studyId,
                    ApplicationStatus.APPROVED
            );

            // 동시
            long firstHistoryCount = historyRepository.countByApplicationId(
                    fixture.firstApplicationId()
            );

            long secondHistoryCount = historyRepository.countByApplicationId(
                    fixture.secondApplicationId()
            );

            // 동시 요청 시 하나만 이력 저장
            assertThat(firstHistoryCount + secondHistoryCount).isEqualTo(1L);

            assertThat(approvedCount).isEqualTo(1L);
        }finally {

            start.countDown();
            executor.shutdown();
        }

    }

    private String approveConcurrently(
            Long applicationId,
            CountDownLatch ready,
            CountDownLatch start
    ) throws InterruptedException {

        // 쓰레드 준비 완료 알림
        ready.countDown();

        if(!start.await(5, TimeUnit.SECONDS)){
            throw new IllegalStateException(
                    "동시성 테스트 시작 신호를 받지 못했습니다."
            );
        }

        try{

            // 승인 성공 시
            decisionService.approve(
                    fixture.ownerLoginId(),
                    applicationId
            );

            return "APPROVED";
        }catch(StudyCapacityExceededException exception){

            // 정원 초과로 승인 실패 시
            return "CAPACITY_EXCEEDED";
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

    // 테스트 데이터 식별 정보
    private record Fixture(

            Long studyId,
            Long firstApplicationId,
            Long secondApplicationId,
            Long ownerId,
            Long applicantAId,
            Long applicantBId,
            String ownerLoginId
    ){
    }
}
