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
class ApplicationCancellationControllerTest {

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
    private EntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Member owner;
    private Member applicant;
    private Member anotherApplicant;

    private Study study;

    private Application firstApplication;
    private Application secondApplication;

    @BeforeEach
    void setUp() {

        owner = createMember();
        applicant = createMember();
        anotherApplicant = createMember();

        study = studyRepository.saveAndFlush(
                Study.create(
                        owner,
                        "Spring 백엔드 스터디",
                        "취소 기능 테스트",
                        StudyMethod.ONLINE,
                        null,
                        1
                )
        );

        firstApplication = createApplication(applicant);
        secondApplication = createApplication(anotherApplicant);

        assertThat(study.getId()).isNotNull();
        assertThat(firstApplication.getId()).isNotNull();
        assertThat(secondApplication.getId()).isNotNull();

        entityManager.clear();
    }

    // PENDING 신청 취소 성공 테스트
    @Test
    void pendingApplicationCanBeCancelled() throws Exception {

        // given
        MockHttpSession session = login(applicant);

        //when
        mockMvc.perform(
                patch("/api/applications/{id}/cancel",
                        firstApplication.getId())
                        .session(session)
                        .with(csrf())
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.applicationId").value(firstApplication.getId()))
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.updatedAt").isNotEmpty());

        //then
        assertApplicationStatus(
                firstApplication.getId(),
                ApplicationStatus.CANCELLED
        );

        assertApprovedCount(0L);
    }

    // 승인된 신청 취소 -> 정원 복구 테스트
    @Test
    void approvedApplicationCanBeCancelled() throws Exception {

        // given
        approveFirstApplication();

        assertApprovedCount(1L);

        MockHttpSession applicantSession = login(applicant);

        //when
        mockMvc.perform(
                patch("/api/applications/{id}/cancel",
                        firstApplication.getId())
                        .session(applicantSession)
                        .with(csrf())
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        //then
        assertApplicationStatus(
                firstApplication.getId(),
                ApplicationStatus.CANCELLED
        );

        // 승인 수 1 -> 0으로 감소
        assertApprovedCount(0L);

        // 빈 자리가 생겼으므로 다른 신청 승인 가능
        MockHttpSession ownerSession = login(owner);

        mockMvc.perform(
                patch("/api/applications/{id}/approve",
                        secondApplication.getId())
                        .session(ownerSession)
                        .with(csrf())
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"));

        assertApprovedCount(1L);
    }

    // 다른 회원의 신청 취소 차단 테스트
    @Test
    void anotherMemberCannotCancelApplication() throws Exception {

        // given
        MockHttpSession session = login(anotherApplicant);

        //when
        mockMvc.perform(
                patch("/api/applications/{id}/cancel",
                        firstApplication.getId())
                        .session(session)
                        .with(csrf())
        )
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("APPLICATION_ACCESS_DENIED"));

        //then
        assertApplicationStatus(
                firstApplication.getId(),
                ApplicationStatus.PENDING
        );
    }

    // REJECTED 신청 취소 불가 테스트
    @Test
    void rejectedApplicationCannotBeCancelled() throws Exception {

        // given
        Application application = applicationRepository.findById(firstApplication.getId())
                .orElseThrow();

        application.reject();

        applicationRepository.flush();
        entityManager.clear();

        MockHttpSession session = login(applicant);

        //when
        mockMvc.perform(
                patch("/api/applications/{id}/cancel",
                        firstApplication.getId())
                        .session(session)
                        .with(csrf())
        )
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_APPLICATION_STATUS"));

        //then
        assertApplicationStatus(
                firstApplication.getId(),
                ApplicationStatus.REJECTED
        );
    }

    // -----------------------------
    // 공통 테스트 메서드
    // -----------------------------

    private Member createMember() {

        String loginId = "cancel_" + UUID.randomUUID()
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

    // 중복 취소 차단 테스트
    @Test
    void cancelledApplicationCannotBeCancelledAgain() throws Exception {

        // given
        MockHttpSession session = login(applicant);

        mockMvc.perform(
                        patch("/api/applications/{id}/cancel",
                                firstApplication.getId())
                                .session(session)
                                .with(csrf())
                )
                .andExpect(status().isOk());

        // when
        mockMvc.perform(
                        patch("/api/applications/{id}/cancel",
                                firstApplication.getId())
                                .session(session)
                                .with(csrf())
                )
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code")
                        .value("INVALID_APPLICATION_STATUS"));

        // then
        assertApplicationStatus(
                firstApplication.getId(),
                ApplicationStatus.CANCELLED
        );

    }

    // 삭제된 스터디의 신청 취소 가능 테스트
    @Test
    void deletedStudyApplicationCanBeCancelled() throws Exception {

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
                        patch("/api/applications/{id}/cancel",
                                firstApplication.getId())
                                .session(session)
                                .with(csrf())
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status")
                        .value("CANCELLED"));

        //then
        assertApplicationStatus(
                firstApplication.getId(),
                ApplicationStatus.CANCELLED
        );
    }

    // 존재하지 않는 신청 404 테스트
    @Test
    void unknownApplicationReturns404() throws Exception {

        // given
        MockHttpSession session = login(applicant);

        //when & then
        mockMvc.perform(
                patch("/api/applications/{id}/cancel",
                        Long.MAX_VALUE)
                        .session(session)
                        .with(csrf())
        )
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("APPLICATION_NOT_FOUND"));
    }

    // 비로그인 요청 차단 테스트
    @Test
    void cannotCancelWithoutAuthentication() throws Exception {

        mockMvc.perform(
                        patch("/api/applications/{id}/cancel",
                                firstApplication.getId())
                                .with(csrf())
                )
                .andExpect(status().isUnauthorized());

        assertApplicationStatus(
                firstApplication.getId(),
                ApplicationStatus.PENDING
        );
    }

    // csrf 토큰 누락 차단 테스트
    @Test
    void cannotCancelWithoutCsrf() throws Exception {

        MockHttpSession session = login(applicant);

        mockMvc.perform(
                        patch("/api/applications/{id}/cancel",
                                firstApplication.getId())
                                .session(session)
                )
                .andExpect(status().isForbidden());

        assertApplicationStatus(
                firstApplication.getId(),
                ApplicationStatus.PENDING
        );
    }

    private Application createApplication(Member member){

        return applicationRepository.saveAndFlush(
                Application.create(
                        member,
                        study,
                        "참가하고 싶습니다."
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
            Long applicationId,
            ApplicationStatus expected
    ){

        entityManager.flush();
        entityManager.clear();

        Application actual = applicationRepository.findById(applicationId)
                .orElseThrow();

        assertThat(actual.getStatus()).isEqualTo(expected);
    }

    private void assertApprovedCount(long expected){

        long count = applicationRepository
                .countByStudy_IdAndStatus(
                        study.getId(),
                        ApplicationStatus.APPROVED
                );

        assertThat(count).isEqualTo(expected);
    }

    private void approveFirstApplication(){

        Application application = applicationRepository
                .findById(firstApplication.getId())
                .orElseThrow();

        application.approve();

        applicationRepository.flush();
        entityManager.clear();
    }

}