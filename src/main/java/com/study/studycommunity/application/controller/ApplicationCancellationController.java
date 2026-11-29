package com.study.studycommunity.application.controller;

import com.study.studycommunity.application.dto.ApplicationDecisionResponse;
import com.study.studycommunity.application.service.ApplicationCancellationService;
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
public class ApplicationCancellationController {

    private final ApplicationCancellationService cancellationService;

    // 신청 취소
    @PatchMapping("/{applicationId}/cancel")
    public ResponseEntity<ApplicationDecisionResponse> cancel(
            @PathVariable Long applicationId,
            Authentication authentication
    ){

        ApplicationDecisionResponse response = cancellationService.cancel(
                authentication.getName(),
                applicationId
        );

        return ResponseEntity.ok(response);
    }
}
