package com.cdy.cdy.domain.project.controller;

import com.cdy.cdy.domain.project.dto.RequestCompleteProject;
import com.cdy.cdy.domain.project.dto.RequestProject;
import com.cdy.cdy.domain.project.dto.ResponseMyProjects;
import com.cdy.cdy.domain.project.dto.ResponseProject;
import com.cdy.cdy.domain.project.service.ProjectService;
import io.swagger.v3.oas.annotations.Operation;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/projects")
@RequiredArgsConstructor
public class ProjectController {

    private final ProjectService projectService;

    @Operation(summary = "프로젝트 목록 조회 (공개)", description = "전체 프로젝트 목록 조회 (비로그인 접근 가능, 오픈톡 링크는 생성자에게만)")
    @GetMapping
    public ResponseEntity<List<ResponseProject>> findAll(Authentication authentication) {
        return ResponseEntity.ok(projectService.findAll(viewerName(authentication)));
    }

    // "/my"가 "/{projectId}"보다 구체적인 경로라 먼저 매칭된다
    @Operation(summary = "마이페이지 프로젝트 목록", description = "내 프로젝트를 진행/신청/완료/관심으로 분류하고 개수(counts)를 함께 반환. 신청·관심은 아직 데이터가 없어 항상 빈 목록")
    @GetMapping("/my")
    public ResponseEntity<ResponseMyProjects> findMine(Authentication authentication) {
        return ResponseEntity.ok(projectService.findMine(authentication.getName()));
    }

    @Operation(summary = "프로젝트 단건 조회", description = "프로젝트 ID로 단건 조회 (오픈톡 링크는 생성자에게만)")
    @GetMapping("/{projectId}")
    public ResponseEntity<ResponseProject> findById(Authentication authentication, @PathVariable Long projectId) {
        return ResponseEntity.ok(projectService.findById(projectId, viewerName(authentication)));
    }

    @Operation(summary = "프로젝트 생성", description = "로그인한 유저가 프로젝트를 생성합니다.")
    @PostMapping
    public ResponseEntity<?> create(Authentication authentication, @RequestBody RequestProject dto) {
        projectService.create(authentication.getName(), dto);
        return ResponseEntity.ok("프로젝트가 생성되었습니다.");
    }

    @Operation(summary = "프로젝트 수정", description = "작성자만 수정 가능합니다.")
    @PutMapping("/{projectId}")
    public ResponseEntity<?> update(Authentication authentication, @PathVariable Long projectId,
                                    @RequestBody RequestProject dto) {
        projectService.update(authentication.getName(), projectId, dto);
        return ResponseEntity.ok("프로젝트가 수정되었습니다.");
    }

    @Operation(summary = "프로젝트 완료", description = "작성자만 가능. 결과물 링크(resultUrl)를 함께 저장하고 완료된 프로젝트를 반환합니다.")
    @PatchMapping("/{projectId}/complete")
    public ResponseEntity<ResponseProject> complete(Authentication authentication, @PathVariable Long projectId,
                                                    @RequestBody(required = false) RequestCompleteProject dto) {
        return ResponseEntity.ok(projectService.complete(authentication.getName(), projectId, dto));
    }

    // 공개 GET은 비로그인이면 Authentication이 null (익명 토큰도 방어)
    private static String viewerName(Authentication authentication) {
        if (authentication == null || authentication instanceof AnonymousAuthenticationToken) return null;
        return authentication.getName();
    }
}
