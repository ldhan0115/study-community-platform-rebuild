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

import static org.assertj.core.api.AssertionsForClassTypes.assertThat;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ApplicationDecisionControllerTest {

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
    private Member outsider;

    private Study study;

    private Application firstApplication;
    private Application secondApplication;

    @BeforeEach
    void setUp() {

        owner = createMember();
        applicant = createMember();
        anotherApplicant = createMember();
        outsider = createMember();

        // 정원 1명짜리 스터디
        study = studyRepository.saveAndFlush(
                Study.create(
                        owner,
                        "Spring 백엔드 스터디",
                        "승인 기능 테스트",
                        StudyMethod.ONLINE,
                        null,
                        1
                )
        );

        firstApplication = createApplication(applicant);
        secondApplication = createApplication(anotherApplicant);

        entityManager.clear();
    }

     // 정상 승인 테스트
    @Test
    void ownerCanApprovePendingApplication() throws Exception {

        // given
        MockHttpSession session = login(owner);

        //when
        mockMvc.perform(
                patch("/api/applications/{id}/approve",
                        firstApplication.getId())
                        .session(session)
                        .with(csrf())
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.applicationId").value(firstApplication.getId()))
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.updatedAt").isNotEmpty());

        //then
        assertApplicationStatus(
                firstApplication.getId(),
                ApplicationStatus.APPROVED
        );
    }

    // 참가 거절 테스트
    @Test
    void ownerCanRejectPendingApplication() throws Exception {

        // given
        MockHttpSession session = login(owner);

        //when
        mockMvc.perform(
                patch("/api/applications/{id}/reject",
                        firstApplication.getId())
                        .session(session)
                        .with(csrf())
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"));

        //then
        assertApplicationStatus(
                firstApplication.getId(),
                ApplicationStatus.REJECTED
        );
    }

    // 다른 회원의 승인 시도 차단 테스트
    @Test
    void nonOwnerCannotApproveApplication() throws Exception {

        // given
        MockHttpSession session = login(outsider);

        //when
        mockMvc.perform(
                patch("/api/applications/{id}/approve",
                        firstApplication.getId())
                        .session(session)
                        .with(csrf())
        )
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("STUDY_ACCESS_DENIED"));

        //then
        assertApplicationStatus(
                firstApplication.getId(),
                ApplicationStatus.PENDING
        );
    }

    // 중복 승인 차단 테스트
    @Test
    void cannotApproveSameApplicationTwice() throws Exception {

        // given
        MockHttpSession session = login(owner);

        mockMvc.perform(
                        patch("/api/applications/{id}/approve",
                                firstApplication.getId())
                                .session(session)
                                .with(csrf())
                )
                .andExpect(status().isOk());


        //when
        mockMvc.perform(
                patch("/api/applications/{id}/approve",
                        firstApplication.getId())
                        .session(session)
                        .with(csrf())
        )
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INVALID_APPLICATION_STATUS"));

        //then
        assertApplicationStatus(
                firstApplication.getId(),
                ApplicationStatus.APPROVED
        );
    }

    // 거절된 신청 승인 시도 실패 테스트
    @Test
    void cannotApproveRejectedApplication() throws Exception {

        // given
        MockHttpSession session = login(owner);

        mockMvc.perform(
                        patch("/api/applications/{id}/reject",
                                firstApplication.getId())
                                .session(session)
                                .with(csrf())
                )
                .andExpect(status().isOk());


        // when
        mockMvc.perform(
                        patch("/api/applications/{id}/approve",
                                firstApplication.getId())
                                .session(session)
                                .with(csrf())
                )
                .andExpect(status().isConflict());

        // then
        assertApplicationStatus(
                firstApplication.getId(),
                ApplicationStatus.REJECTED
        );
    }

    // 정원 초과 승인 방지 테스트
    @Test
    void cannotApproveWhenCapacityIsFull() throws Exception {

        // given
        MockHttpSession session = login(owner);

        // 첫 번째 회원 승인 → 정원 충족
        mockMvc.perform(
                        patch("/api/applications/{id}/approve",
                                firstApplication.getId())
                                .session(session)
                                .with(csrf())
                )
                .andExpect(status().isOk());

        //when
        // 두 번째 회원 승인 차단 -> 409
        mockMvc.perform(
                patch("/api/applications/{id}/approve",
                        secondApplication.getId())
                        .session(session)
                        .with(csrf())
        )
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STUDY_CAPACITY_EXCEEDED"));

        //then
        assertApplicationStatus(
                secondApplication.getId(),
                ApplicationStatus.PENDING
        );

        long approvedCount = applicationRepository.countByStudy_IdAndStatus(
                study.getId(),
                ApplicationStatus.APPROVED
        );

        assertThat(approvedCount).isEqualTo(1L);
    }

    // 마감된 스터디 승인 불가 테스트
    @Test
    void cannotApproveClosedStudy() throws Exception {

        // given
        updateStudyStatusToClosed();

        MockHttpSession session = login(owner);

        //when
        mockMvc.perform(
                patch("/api/applications/{id}/approve",
                        firstApplication.getId())
                        .session(session)
                        .with(csrf())
        )
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STUDY_NOT_OPEN"));

        //then
        assertApplicationStatus(
                firstApplication.getId(),
                ApplicationStatus.PENDING
        );
    }

    // 8. 마감 상태에서 거절 가능 테스트
    @Test
    void ownerCanRejectApplicationOfClosedStudy() throws Exception {

        updateStudyStatusToClosed();

        MockHttpSession session = login(owner);

        mockMvc.perform(
                        patch("/api/applications/{id}/reject",
                                firstApplication.getId())
                                .session(session)
                                .with(csrf())
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status")
                        .value("REJECTED"));
    }

    // 삭제된 스터디 신청 처리 불가 테스트
    @Test
    void cannotDecideApplicationOfDeletedStudy() throws Exception {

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

        MockHttpSession session = login(owner);

        //when
        mockMvc.perform(
                        patch("/api/applications/{id}/approve",
                                firstApplication.getId())
                                .session(session)
                                .with(csrf())
                )
                .andExpect(status().isNotFound());

        //then
        assertApplicationStatus(
                firstApplication.getId(),
                ApplicationStatus.PENDING
        );
    }

    // 존재하지 않는 신청 404처리 테스트
    @Test
    void unknownApplicationReturns404() throws Exception {

        // given
        MockHttpSession session = login(owner);

        // when & then
        mockMvc.perform(
                        patch("/api/applications/{id}/approve",
                                Long.MAX_VALUE)
                                .session(session)
                                .with(csrf())
                )
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code")
                        .value("APPLICATION_NOT_FOUND"));
    }

    // 비로그인 요청 차단 테스트
    @Test
    void cannotApproveWithoutAuthentication() throws Exception {

        mockMvc.perform(
                        patch("/api/applications/{id}/approve",
                                firstApplication.getId())
                                .with(csrf())
                )
                .andExpect(status().isUnauthorized());

        assertApplicationStatus(
                firstApplication.getId(),
                ApplicationStatus.PENDING
        );
    }

    // csrf 토큰 없는 요청 차단 테스트
    @Test
    void cannotApproveWithoutCsrfToken() throws Exception {

        // given
        MockHttpSession session = login(owner);

        // when
        mockMvc.perform(
                        patch("/api/applications/{id}/approve",
                                firstApplication.getId())
                                .session(session)
                )
                .andExpect(status().isForbidden());

        // then
        assertApplicationStatus(
                firstApplication.getId(),
                ApplicationStatus.PENDING
        );
    }



    // -----------------------
    // 공통 메서드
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

    private Application createApplication(Member member) {

        return applicationRepository.saveAndFlush(
                Application.create(
                        member,
                        study,
                        "참가 신청합니다."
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

    private void assertApplicationStatus(
            Long applicationId,
            ApplicationStatus expected
    ){

        entityManager.flush();
        entityManager.clear();

        Application actual = applicationRepository
                .findById(applicationId)
                .orElseThrow();

        assertThat(actual.getStatus()).isEqualTo(expected);
    }

    private void updateStudyStatusToClosed(){

        jdbcTemplate.update(
                """
                    UPDATE study
                    SET status = 'CLOSED'
                    WHERE study_id = ?
                    """,
                study.getId()
        );

        entityManager.clear();
    }

}