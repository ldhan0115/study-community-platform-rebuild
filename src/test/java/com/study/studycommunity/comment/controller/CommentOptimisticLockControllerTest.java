package com.study.studycommunity.comment.controller;

import com.study.studycommunity.comment.domain.Comment;
import com.study.studycommunity.comment.repository.CommentRepository;
import com.study.studycommunity.member.domain.Member;
import com.study.studycommunity.member.repository.MemberRepository;
import com.study.studycommunity.study.domain.Study;
import com.study.studycommunity.study.domain.StudyMethod;
import com.study.studycommunity.study.repository.StudyRepository;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
public class CommentOptimisticLockControllerTest {

    private static final String PASSWORD = "Password123!";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private StudyRepository studyRepository;

    @Autowired
    private CommentRepository commentRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private EntityManager entityManager;

    private Member author;
    private Study study;
    private Long commentId;

    @BeforeEach
    void setUp() {

        author = createMember();

        study = studyRepository.saveAndFlush(
                Study.create(
                        author,
                        "댓글 낙관적 락 테스트",
                        "버전 충돌 확인",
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

        commentId = comment.getId();

        entityManager.clear();
    }

    // 첫 수정은 성공하고 version이 증가
    @Test
    void updatingCommentIncrementsVersion() throws Exception {

        // given
        MockHttpSession session = login();

        //when
        mockMvc.perform(
                patch(
                        "/api/studies/{studyId}/comments/{commentId}",
                        study.getId(),
                        commentId
                )
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                    "content": "첫 번째 수정",
                                    "expectedVersion": 0
                                }
                                """
                        )
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").value("첫 번째 수정"))
                .andExpect(jsonPath("$.version").value(1));

        entityManager.clear();

        //then
        Comment actual = commentRepository
                .findById(commentId)
                .orElseThrow();

        assertThat(actual.getVersion()).isEqualTo(1L);
    }


    //  오래된 버전으로 재수정하면 409 반환
    @Test
    void staleVersionCannotOverwriteComment() throws Exception {

        // given
        MockHttpSession session = login();

        // 첫 수정 : version 0 -> 1
        updateComment(session, "첫 번째 수정", 0)
                .andExpect(status().isOk());

        //when
        // 두 번째 수정 : 예전 버전 0으로 요청 시 충돌
        updateComment(session, "두 번째 수정", 0)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code")
                        .value("COMMENT_VERSION_CONFLICT"));

        entityManager.clear();

        //then
        Comment actual = commentRepository
                .findById(commentId)
                .orElseThrow();

        assertThat(actual.getContent())
                .isEqualTo("첫 번째 수정");

        assertThat(actual.getVersion())
                .isEqualTo(1L);
    }

    // 버전 누락 시 400 반환
    @Test
    void missingVersionReturns400() throws Exception {

        // given
        MockHttpSession session = login();

        //when & then
        mockMvc.perform(
                patch(
                        "/api/studies/{studyId}/comments/{commentId}",
                        study.getId(),
                        commentId
                )
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(
                                """
                                {
                                    "content": 버전 없는 요청
                                }
                                """
                        )
        )
                .andExpect(status().isBadRequest());

    }

    // 예전 버전으로 삭제하면 409 반환
    @Test
    void staleVersionCannotDeleteComment() throws Exception {

        // given
        MockHttpSession session = login();

        updateComment(session, "최신 내용", 0)
                .andExpect(status().isOk());


        //when
        mockMvc.perform(
                delete(
                        "/api/studies/{studyId}/comments/{commentId}",
                        study.getId(),
                        commentId
                )
                        .session(session)
                        .with(csrf())
                        .param("expectedVersion", "0")
        )
                .andExpect(status().isConflict());

        entityManager.clear();

        //then
        Comment actual = commentRepository.findById(commentId)
                .orElseThrow();

        assertThat(actual.getDeletedAt()).isNull();
        assertThat(actual.getContent()).isEqualTo("최신 내용");

    }

    // 최신 버전으로 삭제하면 성공
    @Test
    void currentVersionCanDeleteComment() throws Exception {

        // given
        MockHttpSession session = login();

        updateComment(session, "수정된 댓글", 0)
                .andExpect(status().isOk());

        //when
        mockMvc.perform(
                delete(
                        "/api/studies/{studyId}/comments/{commentId}",
                        study.getId(),
                        commentId
                )
                        .session(session)
                        .with(csrf())
                        .param("expectedVersion", "1")
        )
                .andExpect(status().isNoContent());

        entityManager.clear();

        //then
        Comment actual = commentRepository.findById(commentId)
                .orElseThrow();

        assertThat(actual.getDeletedAt()).isNotNull();
        assertThat(actual.getVersion()).isEqualTo(2L);
    }


    // -------------------
    // 테스트 공통 메서드
    // -------------------

    private ResultActions updateComment(
            MockHttpSession session,
            String content,
            long expectedVersion
    ) throws Exception {

        return mockMvc.perform(
                patch(
                        "/api/studies/{studyId}/comments/{commentId}",
                        study.getId(),
                        commentId
                )
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "content": "%s",
                                    "expectedVersion": %d
                                }
                                """.formatted(content, expectedVersion)
                        )
        );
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

    private MockHttpSession login() throws Exception {

        MvcResult result = mockMvc.perform(
                        post("/api/auth/login")
                                .contentType(
                                        MediaType.APPLICATION_FORM_URLENCODED
                                )
                                .param("loginId", author.getLoginId())
                                .param("password", PASSWORD)
                                .with(csrf())
                )
                .andExpect(status().isNoContent())
                .andReturn();

        MockHttpSession session =
                (MockHttpSession) result.getRequest()
                        .getSession(false);

        assertThat(session).isNotNull();

        return session;
    }
}
