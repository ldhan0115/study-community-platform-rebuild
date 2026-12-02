package com.study.studycommunity.application.controller;

import com.study.studycommunity.application.domain.Application;
import com.study.studycommunity.application.repository.ApplicationRepository;
import com.study.studycommunity.application.service.ApplicationDecisionService;
import com.study.studycommunity.member.domain.Member;
import com.study.studycommunity.member.repository.MemberRepository;
import com.study.studycommunity.study.domain.Study;
import com.study.studycommunity.study.domain.StudyMethod;
import com.study.studycommunity.study.repository.StudyRepository;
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

import java.util.UUID;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
public class ApplicationStatusHistoryControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MemberRepository memberRepository;

    @Autowired
    private StudyRepository studyRepository;

    @Autowired
    private ApplicationRepository applicationRepository;

    @Autowired
    private ApplicationDecisionService decisionService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private Member owner;
    private Member applicant;
    private Member outsider;

    private Long applicationId;

    @BeforeEach
    void setUp() {

        owner = createMember();
        applicant = createMember();
        outsider = createMember();

        Study study = studyRepository.saveAndFlush(
                Study.create(
                        owner,
                        "이력 조회 테스트",
                        "권한 검증",
                        StudyMethod.ONLINE,
                        null,
                        2
                )
        );

        Application application =
                applicationRepository.saveAndFlush(
                        Application.create(
                                applicant,
                                study,
                                "참가 신청"
                        )
                );

        applicationId = application.getId();

        // 조회할 이력 1건 생성
        decisionService.approve(
                owner.getLoginId(),
                applicationId
        );
    }

    // 신청자 본인 조회 테스트
    @Test
    void applicantCanViewHistory() throws Exception {

        // given
        MockHttpSession session = login(applicant);;

        //when & then
        mockMvc.perform(
                get("/api/applications/{id}/history", applicationId)
                        .session(session)
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].action").value("APPROVE"))
                .andExpect(jsonPath("$[0].fromStatus").value("PENDING"))
                .andExpect(jsonPath("$[0].toStatus").value("APPROVED"));
    }

    // 스터디 개설자 신청 목록 조회 테스트
    @Test
    void ownerCanViewHistory() throws Exception {

        // given
        MockHttpSession session = login(owner);

        //when & then
        mockMvc.perform(
                get("/api/applications/{id}/history", applicationId)
                        .session(session)
        )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].actorMemberId").value(owner.getId()));
    }

    // 다른 회원 신청 이력 조회 차단 테스트
    @Test
    void outsiderCannotViewHistory() throws Exception {

        // given
        MockHttpSession session = login(outsider);

        //when & then
        mockMvc.perform(
                get("/api/applications/{id}/history", applicationId)
                        .session(session)
        )
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("APPLICATION_HISTORY_ACCESS_DENIED"));

    }

    // 비로그인 신청 이력 조회 차단 테스트
    @Test
    void unauthenticatedUserCannotViewHistory() throws Exception {

        mockMvc.perform(
                get("/api/applications/{id}/history", applicationId)
        )
                .andExpect(status().isUnauthorized());
    }

    // 존재하지 않는 신청 조회 테스트
    @Test
    void unknownApplicationReturns404() throws Exception {

        // given
        MockHttpSession session = login(applicant);

        // when & then
        mockMvc.perform(
                        get(
                                "/api/applications/{id}/history",
                                Long.MAX_VALUE
                        )
                                .session(session)
                )
                .andExpect(status().isNotFound());
    }

    private Member createMember() {

        String loginId = "mem_" + UUID.randomUUID()
                .toString()
                .replace("-", "")
                .substring(0, 12);

        return memberRepository.saveAndFlush(
                Member.create(
                        loginId,
                        passwordEncoder.encode("Password123!"),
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
                                .param("password", "Password123!")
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
