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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class CommentControllerTest {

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

    private Member owner;
    private Member author;
    private Member other;

    private Study study;

    @BeforeEach
    void setUp() {

        owner = createMember();
        author = createMember();
        other = createMember();

        study = studyRepository.saveAndFlush(
                Study.create(
                        owner,
                        "댓글 테스트",
                        "댓글 작성과 권한 검증",
                        StudyMethod.ONLINE,
                        null,
                        5
                )
        );
    }

    // 댓글 작성 성공 테스트
    @Test
    void createsComment() throws Exception {

        // given
        MockHttpSession session = login(author);

        //when
        mockMvc.perform(
                post("/api/studies/{studyId}/comments", study.getId())
                        .session(session)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "content": "스터디에 관심이 있습니다."
                                }
                                """)
        )
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.commentId").isNumber())
                .andExpect(jsonPath("$.studyId").value(study.getId()))
                .andExpect(jsonPath("$.memberId").value(author.getId()))
                .andExpect(jsonPath("$.content").value("스터디에 관심이 있습니다."))
                .andExpect(jsonPath("$.authorNickname").value(author.getNickname()));

        //then
        assertThat(commentRepository.count()).isGreaterThanOrEqualTo(1L);
    }

    // 비로그인 회원 댓글 작성 차단 테스트
    @Test
    void anonymousUserCannotCreateComment() throws Exception {

        mockMvc.perform(
                        post("/api/studies/{studyId}/comments",
                                study.getId())
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "content": "댓글 내용"
                                        }
                                        """)
                )
                .andExpect(status().isUnauthorized());
    }

    //  csrf 누락 시 댓글 생성 차단 테스트
    @Test
    void createRequiresCsrf() throws Exception {

        // given
        MockHttpSession session = login(author);

        // when & then
        mockMvc.perform(
                        post("/api/studies/{studyId}/comments",
                                study.getId())
                                .session(session)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "content": "댓글 내용"
                                        }
                                        """)
                )
                .andExpect(status().isForbidden());
    }

    // 공백 댓글 차단 테스트
    @Test
    void rejectsBlankContent() throws Exception {

        // given
        MockHttpSession session = login(author);

        // when & then
        mockMvc.perform(
                        post("/api/studies/{studyId}/comments",
                                study.getId())
                                .session(session)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "content": "   "
                                        }
                                        """)
                )
                .andExpect(status().isBadRequest());
    }

    // 댓글 길이 초과 테스트
    @Test
    void rejectsTooLongContent() throws Exception {

        // given
        MockHttpSession session = login(author);

        String tooLong = "a".repeat(1001);

        // when & then
        mockMvc.perform(
                        post("/api/studies/{studyId}/comments",
                                study.getId())
                                .session(session)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(
                                        "{\"content\": \"" + tooLong + "\"}"
                                )
                )
                .andExpect(status().isBadRequest());
    }

    // 비로그인 회원 댓글 목록 조회 가능 테스트
    @Test
    void listsCommentsWithoutLogin() throws Exception {

        // given
        createComment(author, "첫 번째 댓글");
        createComment(other, "두 번째 댓글");

        // when & then
        mockMvc.perform(
                        get("/api/studies/{studyId}/comments",
                                study.getId())
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(10));
    }

    // 댓글 목록 조회 시 올바른 페이징 테스트
    @Test
    void returnsCorrectPaginationMetadata() throws Exception {

        // given
        createComment(author, "댓글 A");
        createComment(author, "댓글 B");
        createComment(other, "댓글 C");

        // when & then
        // 첫 번째 페이지
        mockMvc.perform(
                        get("/api/studies/{studyId}/comments",
                                study.getId())
                                .param("page", "0")
                                .param("size", "2")
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.hasNext").value(true));

        // 두 번째 페이지
        mockMvc.perform(
                        get("/api/studies/{studyId}/comments",
                                study.getId())
                                .param("page", "1")
                                .param("size", "2")
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.last").value(true));
    }

    // 본인 댓글 수정 가능 테스트
    @Test
    void authorCanUpdateComment() throws Exception {

        // given
        Comment comment = createComment(author, "원래 내용");

        MockHttpSession session = login(author);

        // when
        mockMvc.perform(
                        patch(
                                "/api/studies/{studyId}/comments/{commentId}",
                                study.getId(),
                                comment.getId()
                        )
                                .session(session)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "content": "수정된 댓글",
                                            "expectedVersion": 0
                                        }
                                        """)
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content")
                        .value("수정된 댓글"));

        entityManager.flush();
        entityManager.clear();

        // then
        Comment updated = commentRepository
                .findById(comment.getId())
                .orElseThrow();

        assertThat(updated.getContent())
                .isEqualTo("수정된 댓글");
    }

    // 다른 회원이 댓글 수정 시도 시 거부 테스트
     @Test
    void otherMemberCannotUpdateComment() throws Exception {

        // given
        Comment comment = createComment(author, "원래 내용");

        MockHttpSession session = login(other);

        // when
        mockMvc.perform(
                        patch(
                                "/api/studies/{studyId}/comments/{commentId}",
                                study.getId(),
                                comment.getId()
                        )
                                .session(session)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "content": "무단 수정",
                                            "expectedVersion": 0
                                        }
                                        """)
                )
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code")
                        .value("COMMENT_ACCESS_DENIED"));

        entityManager.clear();

        // then
        Comment actual = commentRepository
                .findById(comment.getId())
                .orElseThrow();

        assertThat(actual.getContent())
                .isEqualTo("원래 내용");
    }

    // 본인 댓글 논리 삭제 성공 테스트
    @Test
    void authorCanSoftDeleteComment() throws Exception {

        // given
        Comment comment = createComment(author, "삭제할 댓글");

        MockHttpSession session = login(author);

        // when
        mockMvc.perform(
                        delete(
                                "/api/studies/{studyId}/comments/{commentId}",
                                study.getId(),
                                comment.getId()
                        )
                                .param("expectedVersion", "0")
                                .session(session)
                                .with(csrf())
                )
                .andExpect(status().isNoContent());

        entityManager.flush();
        entityManager.clear();

        // then
        Comment deleted = commentRepository
                .findById(comment.getId())
                .orElseThrow();

        assertThat(deleted.getDeletedAt()).isNotNull();

        // 목록에서는 제외
        mockMvc.perform(
                        get("/api/studies/{studyId}/comments",
                                study.getId())
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0)))
                .andExpect(jsonPath("$.totalElements").value(0));
    }

    // 다른 회원 댓글 삭제 차단 테스트
    @Test
    void otherMemberCannotDeleteComment() throws Exception {

        // given
        Comment comment = createComment(author, "작성자 댓글");

        MockHttpSession session = login(other);


        // whebn
        mockMvc.perform(
                        delete(
                                "/api/studies/{studyId}/comments/{commentId}",
                                study.getId(),
                                comment.getId()
                        )
                                .param("expectedVersion", "0")
                                .session(session)
                                .with(csrf())
                )
                .andExpect(status().isForbidden());

        entityManager.clear();

        // then
        Comment actual = commentRepository
                .findById(comment.getId())
                .orElseThrow();

        assertThat(actual.getDeletedAt()).isNull();
    }

    // 삭제된 댓글 재삭제 차단 테스트
    @Test
    void deletedCommentCannotBeDeletedAgain() throws Exception {

        // given
        Comment comment = createComment(author, "삭제할 댓글");
        MockHttpSession session = login(author);

        // when & then
        mockMvc.perform(
                        delete(
                                "/api/studies/{studyId}/comments/{commentId}",
                                study.getId(),
                                comment.getId()
                        )
                                .param("expectedVersion", "0")
                                .session(session)
                                .with(csrf())
                )
                .andExpect(status().isNoContent());

        mockMvc.perform(
                        delete(
                                "/api/studies/{studyId}/comments/{commentId}",
                                study.getId(),
                                comment.getId()
                        )
                                .param("expectedVersion", "0")
                                .session(session)
                                .with(csrf())
                )
                .andExpect(status().isNotFound());
    }

    // 다른 스터디 소속 댓글 접근 차단 테스트
    @Test
    void commentMustBelongToRequestedStudy() throws Exception {

        // given
        Comment comment = createComment(author, "작성자 댓글");

        Study anotherStudy = studyRepository.saveAndFlush(
                Study.create(
                        owner,
                        "다른 스터디",
                        "소속 검증",
                        StudyMethod.ONLINE,
                        null,
                        5
                )
        );

        MockHttpSession session = login(author);

        // when & then
        mockMvc.perform(
                        patch(
                                "/api/studies/{studyId}/comments/{commentId}",
                                anotherStudy.getId(),
                                comment.getId()
                        )
                                .session(session)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "content": "잘못된 접근",
                                            "expectedVersion": 0
                                        }
                                        """)
                )
                .andExpect(status().isNotFound());
    }

    // 삭제된 스터디에는 댓글 작성 불가 테스트
    @Test
    void cannotCreateCommentOnDeletedStudy() throws Exception {

        // given
        jdbcTemplate.update(
                """
                UPDATE study
                SET deleted_at = CURRENT_TIMESTAMP(6)
                WHERE study_id = ?
                """,
                study.getId()
        );

        entityManager.clear();

        MockHttpSession session = login(author);

        // when & then
        mockMvc.perform(
                        post("/api/studies/{studyId}/comments",
                                study.getId())
                                .session(session)
                                .with(csrf())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "content": "삭제된 스터디 댓글"
                                        }
                                        """)
                )
                .andExpect(status().isNotFound());
    }

    // -----------------------
    // 테스트 공통 메서드
    // -----------------------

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

    private Comment createComment(
            Member member,
            String content
    ) {

        return commentRepository.saveAndFlush(
                Comment.create(
                        study,
                        member,
                        content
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