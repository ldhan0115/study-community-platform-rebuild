package com.study.studycommunity.application.service;

import com.study.studycommunity.application.domain.Application;
import com.study.studycommunity.application.dto.ApplicationStatusHistoryResponse;
import com.study.studycommunity.application.exception.ApplicationHistoryAccessDeniedException;
import com.study.studycommunity.application.exception.ApplicationNotFoundException;
import com.study.studycommunity.application.repository.ApplicationRepository;
import com.study.studycommunity.application.repository.ApplicationStatusHistoryRepository;
import com.study.studycommunity.member.domain.Member;
import com.study.studycommunity.member.repository.MemberRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ApplicationStatusHistoryService {

    private final ApplicationRepository applicationRepository;
    private final ApplicationStatusHistoryRepository historyRepository;
    private final MemberRepository memberRepository;

    // 신청 이력 조회
    public List<ApplicationStatusHistoryResponse> getHistory(
            String loginId,
            Long applicationId
    ){

        // 로그인 회원 조회
        Member member = memberRepository.findByLoginId(loginId)
                .orElseThrow(() ->
                        new AuthenticationCredentialsNotFoundException(
                                "인증된 회원을 찾을 수 없습니다."
                        )
                );

        // 참가 신청 조회
        Application application = applicationRepository.findById(applicationId)
                .orElseThrow(ApplicationNotFoundException::new);

        // 신청자 ID
        Long applicantId = application.getMember().getId();

        // 스터디 개설자 ID
        Long ownerId = application.getStudy().getMember().getId();

        // 조회 권한 확인
        boolean isApplicant = member.getId().equals(applicantId);
        boolean isOwner = member.getId().equals(ownerId);

        if(!isApplicant && !isOwner){
            throw new ApplicationHistoryAccessDeniedException();
        }

        // 이력 조회
        return historyRepository
                .findByApplicationIdOrderByChangedAtAscIdAsc(
                        applicationId
                )
                .stream()
                .map(ApplicationStatusHistoryResponse::from)
                .toList();
    }
}
