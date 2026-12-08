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
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@Slf4j
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
public class AdminCommentControllerTest {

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
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

    private Member admin;
    private Member author;

    private Long studyId;
    private Long commentId;

    @BeforeEach
    void setUp() {

        admin = createMember();
        author = createMember();

        Study study = studyRepository.saveAndFlush(
                Study.create(
                        author,
                        "관리자 테스트",
                        "댓글 블라인드 검증",
                        StudyMethod.ONLINE,
                        null,
                        5
                )
        );

        Comment comment = commentRepository.saveAndFlush(
                Comment.create(
                        study,
                        author,
                        "광고성 댓글"
                )
        );

        studyId = study.getId();
        commentId = comment.getId();

        // 관리자 역할 부여 -> 테스트 트랜잭션 안에서만 변경
        jdbcTemplate.update(
                "UPDATE member SET role = 'ADMIN' WHERE member_id = ?",
                admin.getId()
        );

        // JDBC 직접 수정으로 인한 1차 캐시 불일치 방지
        entityManager.clear();
    }

    // 관리자 블라인드 성공
    @Test
    void adminCanHideComment() throws Exception {

        // given
        MockHttpSession session = login(admin);

        //when
        hideComment(session, 0)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hiddenReason")
                        .value("광고성 댓글"))
                .andExpect(jsonPath("$.version")
                        .value(1))
                .andExpect(jsonPath("$.hiddenAt")
                        .isNotEmpty());

        //then
        // 일반 회원 목록에서는 제외
        mockMvc.perform(
                get(
                        "/api/studies/{studyId}/comments", studyId
                )
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)));

        entityManager.clear();

        Comment actual = commentRepository.findById(commentId)
                .orElseThrow();

        assertThat(actual.getHiddenAt()).isNotNull();
        assertThat(actual.getHiddenByMemberId())
                .isEqualTo(admin.getId());
        assertThat(actual.getVersion()).isEqualTo(1L);

    }

    // 일반 회원의 관리자 API 접근 차단
    @Test
    void regularMemberCannotHideComment() throws Exception {

        // given
        MockHttpSession session = login(author);

        //when
        hideComment(session, 0)
                .andExpect(status().isForbidden());

        entityManager.clear();

        //then
        Comment actual = commentRepository
                .findById(commentId)
                .orElseThrow();

        assertThat(actual.getHiddenAt()).isNull();
    }

    // 비로그인 회원의 관리자 API 접근 차단
    @Test
    void anonymousUserCannotHideComment() throws Exception {

        mockMvc.perform(
                        patch(
                                "/api/admin/comments/{commentId}/hide",
                                commentId
                        )
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "reason": "광고성 댓글",
                                          "expectedVersion": 0
                                        }
                                        """)
                )
                .andExpect(status().isUnauthorized());
    }

    // 블라인드 사유 누락
    @Test
    void blankReasonIsRejected() throws Exception {

        // given
        MockHttpSession session = login(admin);

        // when & then
        mockMvc.perform(
                        patch(
                                "/api/admin/comments/{commentId}/hide",
                                commentId
                        )
                                .session(session)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                          "reason": "   ",
                                          "expectedVersion": 0
                                        }
                                        """)
                )
                .andExpect(status().isBadRequest());
    }

    // 관리자 전용 블라인드 댓글 목록 조회
    @Test
    void adminCanViewHiddenComments() throws Exception {

        // given
        MockHttpSession session = login(admin);

        hideComment(session, 0)
                .andExpect(status().isOk());


        //when & then
        mockMvc.perform(
                get("/api/admin/comments/hidden")
                        .session(session)
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].hiddenReason")
                        .value("광고성 댓글"));

    }

    // 관리자의 댓글 블라인드 해제
    @Test
    void adminCanUnhideComment() throws Exception {

        // given
        MockHttpSession session = login(admin);

        hideComment(session, 0)
                .andExpect(status().isOk());

        //when
        mockMvc.perform(
                patch(
                        "/api/admin/comments/{commentId}/unhide",
                        commentId
                )
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "expectedVersion": 1
                                }
                                """)
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.version").value(2))
                .andExpect(jsonPath("$.hiddenAt").value(nullValue()));

        //then
        // 일반 댓글 목록에 복귀
        mockMvc.perform(
                        get("/api/studies/{studyId}/comments", studyId)
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)));

        entityManager.clear();

        Comment actual = commentRepository
                .findById(commentId)
                .orElseThrow();

        assertThat(actual.getHiddenAt()).isNull();
        assertThat(actual.getHiddenReason()).isNull();
        assertThat(actual.getVersion()).isEqualTo(2L);

    }

    // 예전 버전으로 중복 블라인드 방지
    @Test
    void staleVersionCannotHideComment() throws Exception {

        // given
        MockHttpSession session = login(admin);

        hideComment(session, 0)
                .andExpect(status().isOk());


        //when & then
        hideComment(session, 0)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code")
                        .value("COMMENT_VERSION_CONFLICT"));

    }

    // 블라인드 상태에서 일반 회원 수정 금지
    @Test
    void authorCannotUpdateHiddenComment() throws Exception {

        // given
        MockHttpSession adminSession = login(admin);

        hideComment(adminSession, 0)
                .andExpect(status().isOk());

        MockHttpSession authorSession = login(author);

        //when & then
        mockMvc.perform(
                patch(
                        "/api/studies/{studyId}/comments/{commentId}",
                        studyId,
                        commentId
                )
                        .session(authorSession)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "content": "수정 요청",
                                    "expectedVersion": 1
                                }
                                """)
        )
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code")
                        .value("COMMENT_MODERATION_CONFLICT"));
    }

    // 로그인한 상태에서 권한 회수 시 블라인드 불가
    @Test
    void revokedAdminCannotHideComment() throws Exception {

        // given
        MockHttpSession session = login(admin);

        jdbcTemplate.update(
                "UPDATE member SET role = 'USER' WHERE member_id = ?",
                admin.getId()
        );

        entityManager.clear();

        //when
        hideComment(session, 0)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code")
                        .value("ADMIN_ACCESS_DENIED"));


        //then
        entityManager.clear();

        Comment actual = commentRepository
                .findById(commentId)
                .orElseThrow();

        assertThat(actual.getHiddenAt()).isNull();
    }

    // -----------------------------
    // 테스트 공통 메서드
    // -----------------------------


    private ResultActions hideComment(
            MockHttpSession session,
            long expectedVersion
    ) throws Exception {

        return mockMvc.perform(
                patch(
                        "/api/admin/comments/{commentId}/hide",
                        commentId
                )
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "reason": "광고성 댓글",
                                    "expectedVersion": %d
                                }
                                """.formatted(expectedVersion))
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

    private MockHttpSession login(Member member) throws Exception {

        MvcResult result = mockMvc.perform(
                        post("/api/auth/login")
                                .contentType(
                                        MediaType.APPLICATION_FORM_URLENCODED
                                )
                                .param("loginId", member.getLoginId())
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
