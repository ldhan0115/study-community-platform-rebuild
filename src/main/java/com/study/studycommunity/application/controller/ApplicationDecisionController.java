package com.study.studycommunity.application.controller;

import com.study.studycommunity.application.dto.ApplicationDecisionResponse;
import com.study.studycommunity.application.service.ApplicationDecisionService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/applications")
@RequiredArgsConstructor
public class ApplicationDecisionController {

    private final ApplicationDecisionService decisionService;

    // 신청 승인
    @PatchMapping("/{applicationId}/approve")
    public ResponseEntity<ApplicationDecisionResponse> approve(
            @PathVariable Long applicationId,
            Authentication authentication
    ){

        ApplicationDecisionResponse response = decisionService.approve(
                authentication.getName(),
                applicationId
        );

        return ResponseEntity.ok(response);
    }

    // 신청 거절
    @PatchMapping("/{applicationId}/reject")
    public ResponseEntity<ApplicationDecisionResponse> reject(
            @PathVariable Long applicationId,
            Authentication authentication
    ){

        ApplicationDecisionResponse response = decisionService.reject(
                authentication.getName(),
                applicationId
        );

        return ResponseEntity.ok(response);
    }


}
