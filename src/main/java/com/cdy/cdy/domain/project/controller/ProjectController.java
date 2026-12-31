package com.cdy.cdy.domain.project.controller;

import com.cdy.cdy.domain.project.dto.RequestCompleteProject;
import com.cdy.cdy.domain.project.dto.RequestDecideApplication;
import com.cdy.cdy.domain.project.dto.RequestProject;
import com.cdy.cdy.domain.project.dto.RequestProjectApply;
import com.cdy.cdy.domain.project.dto.ResponseMyProjects;
import com.cdy.cdy.domain.project.dto.ResponseProject;
import com.cdy.cdy.domain.project.dto.ResponseProjectApplication;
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

    @Operation(summary = "프로젝트 목록 조회 (공개)",
            description = "비로그인 접근 가능. 파라미터 없으면 전체 최신순. "
                    + "status=RECRUITING: 모집 중(완료·마감 전, 마감일 안 지남, 인원 남음)만 / "
                    + "sort=deadline: 마감일 가까운 순(마감일 없는 것은 뒤로) / size: 최대 개수")
    @GetMapping
    public ResponseEntity<List<ResponseProject>> findAll(Authentication authentication,
                                                         @RequestParam(required = false) String status,
                                                         @RequestParam(required = false) String sort,
                                                         @RequestParam(required = false) Integer size) {
        return ResponseEntity.ok(projectService.findAll(viewerName(authentication), status, sort, size));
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

    @Operation(summary = "모집 마감", description = "팀장만 가능. 마감한 프로젝트(상세 형태)를 반환합니다.")
    @PatchMapping("/{projectId}/close")
    public ResponseEntity<ResponseProject> close(Authentication authentication, @PathVariable Long projectId) {
        return ResponseEntity.ok(projectService.close(authentication.getName(), projectId));
    }

    @Operation(summary = "프로젝트 삭제",
            description = "팀장만 가능. 행은 남기고 deleted_at을 기록하며 이후 모든 조회에서 빠진다. "
                    + "비로그인 401 / 팀장 아님 403 / 없거나 이미 삭제 404 / 완료한 프로젝트 409")
    @DeleteMapping("/{projectId}")
    public ResponseEntity<?> delete(Authentication authentication, @PathVariable Long projectId) {
        projectService.delete(authentication.getName(), projectId);
        return ResponseEntity.ok("프로젝트가 삭제되었습니다.");
    }

    @Operation(summary = "프로젝트 지원", description = "팀장이 아닌 로그인 회원이 한 번만 지원할 수 있습니다. 모집 중이고 인원이 남아 있어야 합니다.")
    @PostMapping("/{projectId}/applications")
    public ResponseEntity<ResponseProjectApplication> apply(Authentication authentication, @PathVariable Long projectId,
                                                            @RequestBody RequestProjectApply dto) {
        return ResponseEntity.ok(projectService.apply(authentication.getName(), projectId, dto));
    }

    @Operation(summary = "신청자 목록", description = "팀장만 볼 수 있습니다. 최근 신청순.")
    @GetMapping("/{projectId}/applications")
    public ResponseEntity<List<ResponseProjectApplication>> findApplications(Authentication authentication,
                                                                             @PathVariable Long projectId) {
        return ResponseEntity.ok(projectService.findApplications(authentication.getName(), projectId));
    }

    @Operation(summary = "신청 수락/거절", description = "팀장만 가능. body: { status: ACCEPTED | REJECTED }. 대기 중인 신청만 한 번 처리할 수 있습니다.")
    @PatchMapping("/{projectId}/applications/{applicationId}")
    public ResponseEntity<ResponseProjectApplication> decide(Authentication authentication, @PathVariable Long projectId,
                                                             @PathVariable Long applicationId,
                                                             @RequestBody RequestDecideApplication dto) {
        return ResponseEntity.ok(projectService.decide(authentication.getName(), projectId, applicationId, dto));
    }

    // 공개 GET은 비로그인이면 Authentication이 null (익명 토큰도 방어)
    private static String viewerName(Authentication authentication) {
        if (authentication == null || authentication instanceof AnonymousAuthenticationToken) return null;
        return authentication.getName();
    }
}
