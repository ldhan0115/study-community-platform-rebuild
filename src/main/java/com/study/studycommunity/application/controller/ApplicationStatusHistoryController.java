package com.study.studycommunity.application.controller;

import com.study.studycommunity.application.dto.ApplicationStatusHistoryResponse;
import com.study.studycommunity.application.service.ApplicationStatusHistoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/applications")
@RequiredArgsConstructor
public class ApplicationStatusHistoryController {

    private final ApplicationStatusHistoryService historyService;

    // 참가 이력 조회
    @GetMapping("/{applicationId}/history")
    public ResponseEntity<List<ApplicationStatusHistoryResponse>> getHistory(
            @PathVariable("applicationId") Long applicationId,
            Authentication authentication
    ){

        List<ApplicationStatusHistoryResponse> response = historyService.getHistory(
                authentication.getName(),
                applicationId
        );

        return ResponseEntity.ok(response);
    }
}
