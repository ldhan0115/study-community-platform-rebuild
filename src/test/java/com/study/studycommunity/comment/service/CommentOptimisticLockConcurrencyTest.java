package com.study.studycommunity.comment.service;

import com.study.studycommunity.comment.domain.Comment;
import com.study.studycommunity.comment.repository.CommentRepository;
import com.study.studycommunity.member.domain.Member;
import com.study.studycommunity.member.repository.MemberRepository;
import com.study.studycommunity.study.domain.Study;
import com.study.studycommunity.study.domain.StudyMethod;
import com.study.studycommunity.study.repository.StudyRepository;
import jakarta.persistence.OptimisticLockException;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.OptimisticLockingFailureException;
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
public class CommentOptimisticLockConcurrencyTest {

    private static final String PASSWORD = "Password123!";

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private StudyRepository studyRepository;

    @Autowired
    private CommentRepository commentRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private TransactionTemplate transactionTemplate;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Fixture fixture;

    private enum Operation{
        UPDATE_A,
        UPDATE_B,
        DELETE
    }

    @BeforeEach
    void setUp(){

        fixture = transactionTemplate.execute(status -> {

            Member author = createMember();

            Study study = studyRepository.saveAndFlush(
                    Study.create(
                            author,
                            "댓글 낙관적 락 동시성 테스트",
                            "동시 수정 및 삭제 검증",
                            StudyMethod.ONLINE,
                            null,
                            5
                    )
            );

            Comment comment = commentRepository.saveAndFlush(
                    Comment.create(
                            study,
                            author,
                            "원본 댓글"
                    )
            );

            return new Fixture(
                    author.getId(),
                    study.getId(),
                    comment.getId()
            );

        });

    }

    @AfterEach
    void tearDown() {

        if (fixture == null) {
            return;
        }

        transactionTemplate.executeWithoutResult(status -> {

            int deletedComments = jdbcTemplate.update(
                    "DELETE FROM comment WHERE comment_id = ?",
                    fixture.commentId()
            );

            int deletedStudies = jdbcTemplate.update(
                    "DELETE FROM study WHERE study_id = ?",
                    fixture.studyId()
            );

            int deletedMembers = jdbcTemplate.update(
                    "DELETE FROM member WHERE member_id = ?",
                    fixture.authorId()
            );

            assertThat(deletedComments).isEqualTo(1);
            assertThat(deletedStudies).isEqualTo(1);
            assertThat(deletedMembers).isEqualTo(1);
        });
    }

    // 같은 댓글에 대한 동시 수정
    @Test
    void concurrentUpdatesAllowOnlyOneSuccess() throws Exception {

        List<String> results = executeRace(
                Operation.UPDATE_A,
                Operation.UPDATE_B
        );

        assertThat(results)
                .containsExactlyInAnyOrder(
                        "SUCCESS",
                        "CONFLICT"
                );

        Comment actual = commentRepository.findById(fixture.commentId())
                .orElseThrow();

        // 두 번 변경 시도했지만 한 번만 반영
        assertThat(actual.getVersion()).isEqualTo(1L);

        assertThat(actual.getContent())
                .isIn(
                        "PC에서 수정",
                        "노트북에서 수정"
                );

        assertThat(actual.getDeletedAt()).isNull();
    }

    // 댓글 수정과 삭제 동시 실행하면 하나만 성공
    @Test
    void concurrentUpdateAndDeleteAllowOnlyOneSuccess() throws Exception {

        List<String> results = executeRace(
                Operation.UPDATE_A,
                Operation.DELETE
        );

        assertThat(results)
                .containsExactlyInAnyOrder(
                        "SUCCESS",
                        "CONFLICT"
                );

        Comment actual = commentRepository.findById(fixture.commentId())
                .orElseThrow();

        assertThat(actual.getVersion())
                .isEqualTo(1L);

        boolean updateWon = actual.getContent().equals("PC에서 수정")
                && actual.getDeletedAt() == null;

        boolean deleteWon = actual.getContent().equals("원본 댓글")
                && actual.getDeletedAt() != null;

        assertThat(updateWon || deleteWon).isTrue();

    }

    // ---------------------------
    // 공통 동시성 테스트 실행 메서드
    // ---------------------------

    private List<String> executeRace(
            Operation firstOperation,
            Operation secondOperation
    )  throws Exception{

        ExecutorService executor = Executors.newFixedThreadPool(2);

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        try{

            Future<String> first = executor.submit(() ->
                    runOperation(
                            firstOperation,
                            ready,
                            start
                    )
            );

            Future<String> second = executor.submit(() ->
                    runOperation(
                            secondOperation,
                            ready,
                            start
                    )
            );

            // 두 스레드가 댓글을 읽을 때까지 기다림
            assertThat(
                    ready.await(5, TimeUnit.SECONDS)
            ).isTrue();

            // 변경 시작
            start.countDown();

            String firstResult = first.get(15, TimeUnit.SECONDS);

            String secondResult = second.get(15, TimeUnit.SECONDS);

            return List.of(firstResult, secondResult);

        }finally {

            start.countDown();
            executor.shutdown();
        }
    }

    // 각 작업은 독립적인 DB 트랜잭션 사용
    private String runOperation(
            Operation operation,
            CountDownLatch ready,
            CountDownLatch start
    ){

        try {

            return transactionTemplate.execute(status -> {

                // 동일한 댓글의 현재 버전 읽기
                Comment comment = commentRepository.findById(fixture.commentId())
                        .orElseThrow();

                assertThat(comment.getVersion()).isZero();

                // 읽기 완료 알림
                ready.countDown();

                // 두 트랜젝션이 모두 읽은 뒤 진행
                awaitStart(start);

                // 서로 다른 작업 실행
                switch (operation) {

                    case UPDATE_A -> comment.update("PC에서 수정");

                    case UPDATE_B -> comment.update("노트북에서 수정");

                    case DELETE -> comment.delete();
                }

                // version 업데이트
                commentRepository.flush();

                return "SUCCESS";

            });

        }catch (
                OptimisticLockingFailureException
                | OptimisticLockException exception
        ){
            return "CONFLICT";
        }
    }

    private void awaitStart(CountDownLatch start) {

        try{
            if(!start.await(5, TimeUnit.SECONDS)){
                throw new IllegalStateException(
                        "동시성 테스트 시작 신호를 받지 못했습니다."
                );
            }
        }catch (InterruptedException exception){

            Thread.currentThread().interrupt();

            throw new IllegalStateException(
                    "테스트 스레드가 중단되었습니다.",
                    exception
            );
        }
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

    private record Fixture(
            Long authorId,
            Long studyId,
            Long commentId
    ){
    }
}
