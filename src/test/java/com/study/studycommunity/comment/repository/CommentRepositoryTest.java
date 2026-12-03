package com.study.studycommunity.comment.repository;

import com.study.studycommunity.comment.domain.Comment;
import com.study.studycommunity.member.domain.Member;
import com.study.studycommunity.member.repository.MemberRepository;
import com.study.studycommunity.study.domain.Study;
import com.study.studycommunity.study.domain.StudyMethod;
import com.study.studycommunity.study.repository.StudyRepository;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import org.assertj.core.api.Assertions;
import org.hibernate.Hibernate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;

import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
public class CommentRepositoryTest {

    @Autowired
    private CommentRepository commentRepository;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private StudyRepository studyRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private EntityManager entityManager;

    // 댓글 로딩 시 연관 객체 회원이 함께 로딩 되는지 확인
    @Test
    void loadsCommentAuthorsWithEntityGraph(){

        // given
        String loginId = "mem_" + UUID.randomUUID()
                .toString()
                .replace("-", "")
                .substring(0, 12);

        Member member = memberRepository.saveAndFlush(
                Member.create(
                        loginId,
                        passwordEncoder.encode("Password123!"),
                        loginId + "@test.com",
                        loginId
                )
        );

        Study study = studyRepository.saveAndFlush(
                Study.create(
                        member,
                        "댓글 EntityGraph 테스트",
                        "작성자 로딩 검증",
                        StudyMethod.ONLINE,
                        null,
                        5
                )
        );

        commentRepository.saveAndFlush(
                Comment.create(study, member, "첫 번째 댓글")
        );

        commentRepository.saveAndFlush(
                Comment.create(study, member, "두 번째 댓글")
        );

        Long studyId = study.getId();

        entityManager.flush();
        entityManager.clear();

        PageRequest pageable = PageRequest.of(
                0,
                10,
                Sort.by(
                        Sort.Order.desc("createdAt"),
                        Sort.Order.desc("id")
                )
        );

        // when
        Page<Comment> result =
                commentRepository.findPageByStudyId(
                        studyId,
                        pageable
                );

        //then
        assertThat(result.getContent()).hasSize(2);

        for(Comment comment : result.getContent()){
            assertThat(
                    Hibernate.isInitialized(comment.getMember())
            ).isTrue();
        }
    }

}
