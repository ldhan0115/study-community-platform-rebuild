package com.study.studycommunity.application.controller;

import com.study.studycommunity.application.dto.ApplicationDecisionResponse;
import com.study.studycommunity.application.service.ApplicationReapplicationService;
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
public class ApplicationReapplicationController {

    private final ApplicationReapplicationService reapplicationService;

    // 참가 재신청
    @PatchMapping("/{applicationId}/reapply")
    public ResponseEntity<ApplicationDecisionResponse> reapply(
            @PathVariable("applicationId") Long applicationId,
            Authentication authentication
    ){

        ApplicationDecisionResponse response = reapplicationService.reapply(
                authentication.getName(),
                applicationId
        );

        return ResponseEntity.ok(response);
    }
}
