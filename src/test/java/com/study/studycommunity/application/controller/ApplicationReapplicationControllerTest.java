package com.study.studycommunity.application.controller;

import com.study.studycommunity.application.domain.Application;
import com.study.studycommunity.application.domain.ApplicationStatus;
import com.study.studycommunity.application.repository.ApplicationRepository;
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

import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ApplicationReapplicationControllerTest {

    private static final String PASSWORD = "Password123!";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private StudyRepository studyRepository;

    @Autowired
    private ApplicationRepository applicationRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

    private Member owner;
    private Member applicant;
    private Member outsider;

    private Study study;

    private Long applicationId;

    @BeforeEach
    void setUp(){

        owner = createMember();
        applicant = createMember();
        outsider = createMember();

        study = studyRepository.saveAndFlush(
                Study.create(
                        owner,
                        "재신청 테스트",
                        "참가 신청 재활성화 검증",
                        StudyMethod.ONLINE,
                        null,
                        2
                )
        );

        Application application = applicationRepository.saveAndFlush(
                Application.create(
                        applicant,
                        study,
                        "참가 신청합니다."
                )
        );

        // 최초 신청을 취소 상태로 변경
        application.cancel();
        applicationRepository.flush();

        applicationId = application.getId();

        entityManager.clear();
    }

    // 취소된 신청 재신청 성공 테스트
    @Test
    void cancelledApplicationCanBeReapplied() throws Exception {

        // given
        MockHttpSession session = login(applicant);

        //when
        mockMvc.perform(
                patch("/api/applications/{id}/reapply", applicationId)
                        .session(session)
                        .with(csrf())
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.applicationId").value(applicationId))
                .andExpect(jsonPath("$.status").value("PENDING"));

        //then
        assertApplicationStatus(ApplicationStatus.PENDING);
    }

    // 재신청 시 기존에 있던 신청 사용 테스트
    @Test
    void reapplicationReusesExistingApplication() throws Exception {

        // given
        Application original = applicationRepository.findById(applicationId)
                .orElseThrow();

        LocalDateTime originalCreatedAt = original.getCreatedAt();
        String originalMessage = original.getMessage();

        entityManager.clear();

        MockHttpSession session = login(applicant);

        //when
        mockMvc.perform(
                patch("/api/applications/{id}/reapply", applicationId)
                        .session(session)
                        .with(csrf())
        )
                .andExpect(status().isOk());

        entityManager.flush();
        entityManager.clear();

        Application actual = applicationRepository.findById(applicationId)
                .orElseThrow();

        //then
        assertThat(actual.getId()).isEqualTo(applicationId);
        assertThat(actual.getStatus()).isEqualTo(ApplicationStatus.PENDING);
        assertThat(actual.getCreatedAt()).isEqualTo(originalCreatedAt);
        assertThat(actual.getMessage()).isEqualTo(originalMessage);

        Integer rowCount = jdbcTemplate.queryForObject(
                """
                        SELECT COUNT(*)
                        FROM application
                        WHERE study_id = ?
                         AND member_id = ?
                        """,
                Integer.class,
                study.getId(),
                applicant.getId()
        );

        assertThat(rowCount).isEqualTo(1);

    }

    // 다른 회원이 재신청 불가 테스트
    @Test
    void anotherMemberCannotReapply() throws Exception {

        // given
        MockHttpSession session = login(outsider);

        //when
        mockMvc.perform(
                patch("/api/applications/{id}/reapply", applicationId)
                        .session(session)
                        .with(csrf())
        )
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("APPLICATION_ACCESS_DENIED"));

        //then
        assertApplicationStatus(ApplicationStatus.CANCELLED);
    }

    // PENDING인 신청 재신청 차단 테스트
    @Test
    void pendingApplicationCannotBeReapplied() throws Exception {

        // given
        Application application = applicationRepository.findById(applicationId)
                .orElseThrow();

        application.reapply();
        applicationRepository.flush();
        entityManager.clear();

        MockHttpSession session = login(applicant);

        //when
        mockMvc.perform(
                patch("/api/applications/{id}/reapply", applicationId)
                        .session(session)
                        .with(csrf())
        )
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_APPLICATION_STATUS"));

        //then
        assertApplicationStatus(ApplicationStatus.PENDING);
    }

    // APPROVED 상태 신청 재신청 차단 테스트
    @Test
    void approvedApplicationCannotBeReapplied() throws Exception {

        // given
        Application application = applicationRepository.findById(applicationId)
                .orElseThrow();

        application.reapply();
        application.approve();

        applicationRepository.flush();
        entityManager.clear();

        MockHttpSession session = login(applicant);

        //when
        mockMvc.perform(
                patch("/api/applications/{id}/reapply", applicationId)
                        .session(session)
                        .with(csrf())
        )
                .andExpect(status().isConflict());

        //then
        assertApplicationStatus(ApplicationStatus.APPROVED);
    }

    // REJECTED 상태 재신청 차단 테스트
    @Test
    void rejectedApplicationCannotBeReapplied() throws Exception {

        // given
        Application application = applicationRepository.findById(applicationId)
                .orElseThrow();

        application.reapply();
        application.reject();

        applicationRepository.flush();
        entityManager.clear();

        MockHttpSession session = login(applicant);

        //when
        mockMvc.perform(
                        patch(
                                "/api/applications/{id}/reapply",
                                applicationId
                        )
                                .session(session)
                                .with(csrf())
                )
                .andExpect(status().isConflict());

        //then
        assertApplicationStatus(ApplicationStatus.REJECTED);
    }

    // 모집 마감 스터디 재신청 차단 테스트
    @Test
    void closedStudyCannotAcceptReapplication() throws Exception {

        // given
        jdbcTemplate.update(
                """
                    UPDATE study
                    SET status = 'CLOSED'
                    WHERE study_id = ?
                    """,
                study.getId()
        );

        entityManager.clear();

        MockHttpSession session = login(applicant);

        //when
        mockMvc.perform(
                        patch(
                                "/api/applications/{id}/reapply",
                                applicationId
                        )
                                .session(session)
                                .with(csrf())
                )
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code")
                        .value("STUDY_NOT_OPEN"));


        //then
        assertApplicationStatus(ApplicationStatus.CANCELLED);
    }

    // 논리 삭제된 스터디 재신청 차단 테스트
    @Test
    void deletedStudyCannotAcceptReapplication() throws Exception {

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

        MockHttpSession session = login(applicant);

        //when
        mockMvc.perform(
                        patch(
                                "/api/applications/{id}/reapply",
                                applicationId
                        )
                                .session(session)
                                .with(csrf())
                )
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code")
                        .value("STUDY_NOT_FOUND"));

        //then
        assertApplicationStatus(ApplicationStatus.CANCELLED);
    }

    // 존재하지 않는 Application에 재신청 차단 테스트
    @Test
    void unknownApplicationReturns404() throws Exception {

        // given
        MockHttpSession session = login(applicant);

        // when & then
        mockMvc.perform(
                        patch(
                                "/api/applications/{id}/reapply",
                                Long.MAX_VALUE
                        )
                                .session(session)
                                .with(csrf())
                )
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code")
                        .value("APPLICATION_NOT_FOUND"));
    }

    // 비로그인 차단 테스트
    @Test
    void unauthenticatedRequestIsRejected() throws Exception {

        mockMvc.perform(
                        patch(
                                "/api/applications/{id}/reapply",
                                applicationId
                        )
                                .with(csrf())
                )
                .andExpect(status().isUnauthorized());
    }

    // csrf 누락 차단 테스트
    @Test
    void missingCsrfIsRejected() throws Exception {

        MockHttpSession session = login(applicant);

        mockMvc.perform(
                        patch(
                                "/api/applications/{id}/reapply",
                                applicationId
                        )
                                .session(session)
                )
                .andExpect(status().isForbidden());
    }

    // -----------------------
    // 테스트 공통 메서드
    // -----------------------


    private Member createMember(){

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

    private MockHttpSession login(Member member) throws Exception {

        MvcResult result = mockMvc.perform(
                        post("/api/auth/login")
                                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                                .param("loginId", member.getLoginId())
                                .param("password", PASSWORD)
                                .with(csrf())
                )
                .andExpect(status().isNoContent())
                .andReturn();

        MockHttpSession session = (MockHttpSession) result.getRequest().getSession(false);

        assertThat(session).isNotNull();

        return session;
    }

    private void assertApplicationStatus(
            ApplicationStatus expected
    ){

        Application application = applicationRepository.findById(applicationId)
                .orElseThrow();

        assertThat(application.getStatus()).isEqualTo(expected);
    }
}