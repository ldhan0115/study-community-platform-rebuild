package com.study.studycommunity.comment.service;

import com.study.studycommunity.comment.domain.Comment;
import com.study.studycommunity.comment.repository.CommentRepository;
import com.study.studycommunity.member.domain.Member;
import com.study.studycommunity.member.repository.MemberRepository;
import com.study.studycommunity.study.domain.Study;
import com.study.studycommunity.study.domain.StudyMethod;
import com.study.studycommunity.study.repository.StudyRepository;
import jakarta.persistence.OptimisticLockException;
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
public class CommentModerationConcurrencyTest {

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

    @BeforeEach
    void setUp(){

        fixture = transactionTemplate.execute(status -> {

            Member admin = createMember();
            Member author = createMember();

            Study study = studyRepository.saveAndFlush(
                    Study.create(
                            author,
                            "관리자 댓글 동시성 테스트",
                            "블라인드와 수정 충돌",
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
                    admin.getId(),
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

            jdbcTemplate.update(
                    "DELETE FROM comment WHERE comment_id = ?",
                    fixture.commentId()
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
                    fixture.adminId(),
                    fixture.authorId()
            );
        });
    }

    // 동시에 관리자의 블라인드 처리, 일반 회원의 수정 시도하면 하나만 성공
    @Test
    void concurrentHideAndUpdateAllowOnlyOneSuccess() throws Exception{

        ExecutorService executor = Executors.newFixedThreadPool(2);

        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);

        try{

            Future<String> hideFuture = executor.submit(
                    () -> runOperation(true, ready, start)
            );

            Future<String> updateFuture = executor.submit(
                    () -> runOperation(false, ready, start)
            );

            assertThat(
                    ready.await(5, TimeUnit.SECONDS)
            ).isTrue();

            start.countDown();

            String hideResult = hideFuture.get(15, TimeUnit.SECONDS);
            String updateResult = updateFuture.get(15, TimeUnit.SECONDS);

            assertThat(List.of(hideResult, updateResult))
                    .containsExactlyInAnyOrder(
                            "SUCCESS",
                            "CONFLICT"
                    );

            Comment actual = commentRepository.findById(fixture.commentId())
                    .orElseThrow();

            assertThat(actual.getVersion()).isEqualTo(1L);

            boolean hideWon = actual.getHiddenAt() != null
                    && actual.getContent().equals("원본 댓글");

            boolean updateWon =
                    actual.getHiddenAt() == null
                            && actual.getContent().equals("수정된 댓글");

            assertThat(hideWon || updateWon).isTrue();

        }finally{

            start.countDown();

            executor.shutdown();
        }
    }

    private String runOperation(
            boolean hide,
            CountDownLatch ready,
            CountDownLatch start
    ){

        try{

            return transactionTemplate.execute(status -> {

                Comment comment = commentRepository.findById(fixture.commentId())
                        .orElseThrow();

                // 두 스레드 모두 Version0으로 읽음
                assertThat(comment.getVersion()).isZero();

                ready.countDown();

                try{

                    if(!start.await(5, TimeUnit.SECONDS)){
                        throw new IllegalStateException(
                                "테스트 시작 신호를 받지 못했습니다."
                        );
                    }
                } catch (InterruptedException exception){

                    Thread.currentThread().interrupt();

                    throw new IllegalStateException(
                            "테스트 스레드 중단",
                            exception
                    );
                }

                if(hide){

                    // 관리자 블라인드
                    comment.hide(
                            fixture.adminId(),
                            "운영 정책 위반"
                    );
                }else{

                    // 작성자 수정
                    comment.update("수정된 댓글");
                }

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
            Long adminId,
            Long authorId,
            Long studyId,
            Long commentId
    ) {
    }

}
