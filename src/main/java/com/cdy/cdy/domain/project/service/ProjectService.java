package com.cdy.cdy.domain.project.service;

import com.cdy.cdy.domain.project.dto.RequestCompleteProject;
import com.cdy.cdy.domain.project.dto.RequestProject;
import com.cdy.cdy.domain.project.dto.ResponseMyProjects;
import com.cdy.cdy.domain.project.dto.ResponseProject;
import com.cdy.cdy.domain.project.entity.Project;
import com.cdy.cdy.domain.project.entity.ProjectQuestion;
import com.cdy.cdy.domain.project.repository.ProjectQuestionRepository;
import com.cdy.cdy.domain.project.repository.ProjectRepository;
import com.cdy.cdy.domain.users.entity.Users;
import com.cdy.cdy.domain.users.repository.UserRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class ProjectService {

    private static final int MAX_QUESTIONS = 3;
    private static final int MAX_URL_LENGTH = 500;

    private final ProjectRepository projectRepository;
    private final ProjectQuestionRepository projectQuestionRepository;
    private final UserRepository userRepository;

    // 전체 프로젝트 목록 조회 (공개). viewerUsername은 비로그인이면 null
    public List<ResponseProject> findAll(String viewerUsername) {
        List<Project> projects = projectRepository.findAllByIsDeletedFalseOrderByCreatedAtDesc();
        Long viewerId = findViewerId(viewerUsername);

        // userId 목록으로 유저 정보 한번에 조회
        List<Long> userIds = projects.stream().map(Project::getUserId).distinct().toList();
        Map<Long, Users> userMap = userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(Users::getId, u -> u));

        // 질문도 프로젝트 id 목록으로 한번에 조회
        Map<Long, List<String>> questionMap = findQuestionMap(projects.stream().map(Project::getId).toList());

        return projects.stream()
                .map(p -> toResponse(p, userMap.get(p.getUserId()),
                        questionMap.getOrDefault(p.getId(), List.of()), viewerId))
                .toList();
    }

    // 단건 조회. viewerUsername은 비로그인이면 null
    public ResponseProject findById(Long id, String viewerUsername) {
        Project p = findActiveProject(id);
        Users user = userRepository.findById(p.getUserId()).orElse(null);
        return toResponse(p, user, findQuestionContents(p.getId()), findViewerId(viewerUsername));
    }

    // 마이페이지 프로젝트 목록 (내가 만든 프로젝트를 진행/완료로 분류)
    public ResponseMyProjects findMine(String username) {
        Users user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("존재하지 않는 사용자"));
        List<Project> projects = projectRepository.findAllByUserIdAndIsDeletedFalseOrderByCreatedAtDesc(user.getId());

        List<Long> projectIds = projects.stream().map(Project::getId).toList();
        Map<Long, List<String>> questionMap = findQuestionMap(projectIds);
        List<ResponseProject> mine = projects.stream()
                .map(p -> toResponse(p, user, questionMap.getOrDefault(p.getId(), List.of()), user.getId()))
                .toList();

        List<ResponseProject> ongoing = mine.stream().filter(p -> p.getCompletedAt() == null).toList();
        List<ResponseProject> completed = mine.stream().filter(p -> p.getCompletedAt() != null).toList();
        // 지원·좋아요 테이블이 생기면 여기서 채운다
        List<ResponseProject> applied = List.of();
        List<ResponseProject> liked = List.of();

        long all = Stream.of(ongoing, applied, completed, liked)
                .flatMap(List::stream)
                .map(ResponseProject::getId)
                .distinct()
                .count();

        return ResponseMyProjects.builder()
                .counts(ResponseMyProjects.Counts.builder()
                        .all((int) all)
                        .ongoing(ongoing.size())
                        .applied(applied.size())
                        .completed(completed.size())
                        .liked(liked.size())
                        .build())
                .ongoing(ongoing)
                .applied(applied)
                .completed(completed)
                .liked(liked)
                .build();
    }

    // 프로젝트 생성
    @Transactional
    public void create(String username, RequestProject dto) {
        Users user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("존재하지 않는 사용자"));
        List<String> questions = normalizeQuestions(dto.getQuestions());

        Project project = Project.builder()
                .userId(user.getId())
                .title(dto.getTitle())
                .slogan(dto.getSlogan())
                .description(dto.getDescription())
                .imageUrl(dto.getImageUrl())
                .maxParticipants(dto.getMaxParticipants())
                .deadline(dto.getDeadline())
                .question(questions != null && !questions.isEmpty() ? questions.get(0) : dto.getQuestion())
                .openTalkUrl(dto.getOpenTalkUrl())
                .seasonYear(dto.getSeasonYear())
                .seasonType(dto.getSeasonType())
                .coverColor(dto.getCoverColor())
                .skills(dto.getSkills() != null ? dto.getSkills() : new ArrayList<>())
                .positions(dto.getPositions() != null ? dto.getPositions() : new ArrayList<>())
                .build();

        projectRepository.save(project);
        if (questions != null) saveQuestions(project.getId(), questions);
    }

    // 프로젝트 수정
    @Transactional
    public void update(String username, Long projectId, RequestProject dto) {
        Project project = findOwnedProject(username, projectId, "작성자만 수정할 수 있습니다.");
        List<String> questions = normalizeQuestions(dto.getQuestions());

        project.update(dto.getTitle(), dto.getSlogan(), dto.getDescription(), dto.getImageUrl(),
                dto.getMaxParticipants(), dto.getDeadline(), dto.getQuestion(), dto.getOpenTalkUrl(),
                dto.getSkills() != null ? dto.getSkills() : new ArrayList<>(),
                dto.getPositions() != null ? dto.getPositions() : new ArrayList<>());
        project.updateSeason(dto.getSeasonYear(), dto.getSeasonType(), dto.getCoverColor());

        // questions를 보낸 경우에만 질문 목록을 통째로 교체 (null이면 기존 질문 유지)
        if (questions != null) {
            projectQuestionRepository.deleteAllByProjectId(projectId);
            saveQuestions(projectId, questions);
            project.changeLegacyQuestion(questions.isEmpty() ? null : questions.get(0));
        }
    }

    // 프로젝트 완료 처리 (결과물 링크 함께 저장)
    @Transactional
    public ResponseProject complete(String username, Long projectId, RequestCompleteProject dto) {
        Project project = findOwnedProject(username, projectId, "작성자만 완료 처리할 수 있습니다.");
        project.complete(normalizeResultUrl(dto != null ? dto.getResultUrl() : null));

        Users user = userRepository.findById(project.getUserId()).orElse(null);
        return toResponse(project, user, findQuestionContents(projectId), project.getUserId());
    }

    private Project findActiveProject(Long projectId) {
        Project p = projectRepository.findById(projectId)
                .orElseThrow(() -> new EntityNotFoundException("존재하지 않는 프로젝트"));
        if (p.getIsDeleted()) throw new EntityNotFoundException("삭제된 프로젝트");
        return p;
    }

    private Project findOwnedProject(String username, Long projectId, String notOwnerMessage) {
        Users user = userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("존재하지 않는 사용자"));
        Project project = findActiveProject(projectId);
        if (!project.getUserId().equals(user.getId()))
            throw new IllegalArgumentException(notOwnerMessage);
        return project;
    }

    private Long findViewerId(String viewerUsername) {
        if (viewerUsername == null) return null;
        return userRepository.findByUsername(viewerUsername).map(Users::getId).orElse(null);
    }

    /**
     * 오픈톡 링크 공개 대상.
     * 지금은 프로젝트 생성자만 — 백엔드에 프로젝트 지원/승인 데이터가 아직 없어
     * 승인 멤버는 판별할 수 없다. 지원 기능이 생기면 여기서 승인 멤버도 허용할 것.
     */
    private boolean canViewOpenTalk(Project project, Long viewerId) {
        return viewerId != null && viewerId.equals(project.getUserId());
    }

    // 프로젝트 id → 질문 목록(순서대로). 빈 IN 절을 피하려고 id가 없으면 바로 반환
    private Map<Long, List<String>> findQuestionMap(List<Long> projectIds) {
        if (projectIds.isEmpty()) return Map.of();
        return projectQuestionRepository.findAllByProjectIdInOrderBySortOrderAsc(projectIds).stream()
                .collect(Collectors.groupingBy(ProjectQuestion::getProjectId,
                        Collectors.mapping(ProjectQuestion::getContent, Collectors.toList())));
    }

    private List<String> findQuestionContents(Long projectId) {
        return projectQuestionRepository.findAllByProjectIdOrderBySortOrderAsc(projectId).stream()
                .map(ProjectQuestion::getContent)
                .toList();
    }

    // null은 "보내지 않음"으로 그대로 두고, 공백 항목은 버린 뒤 최대 개수 검사
    private List<String> normalizeQuestions(List<String> questions) {
        if (questions == null) return null;
        List<String> cleaned = questions.stream()
                .filter(q -> q != null && !q.isBlank())
                .map(String::trim)
                .toList();
        if (cleaned.size() > MAX_QUESTIONS)
            throw new IllegalArgumentException("질문은 최대 " + MAX_QUESTIONS + "개까지 등록할 수 있습니다.");
        return cleaned;
    }

    private void saveQuestions(Long projectId, List<String> questions) {
        projectQuestionRepository.saveAll(IntStream.range(0, questions.size())
                .mapToObj(i -> ProjectQuestion.builder()
                        .projectId(projectId)
                        .sortOrder(i)
                        .content(questions.get(i))
                        .build())
                .toList());
    }

    private String normalizeResultUrl(String resultUrl) {
        if (resultUrl == null || resultUrl.isBlank()) return null;
        String url = resultUrl.trim();
        if (!url.startsWith("http://") && !url.startsWith("https://"))
            throw new IllegalArgumentException("결과물 링크는 http:// 또는 https://로 시작해야 합니다.");
        if (url.length() > MAX_URL_LENGTH)
            throw new IllegalArgumentException("결과물 링크는 " + MAX_URL_LENGTH + "자 이하여야 합니다.");
        return url;
    }

    private ResponseProject toResponse(Project p, Users user, List<String> questionRows, Long viewerId) {
        // project_question이 비어 있으면 기존 단일 질문을 questions[0]으로 내려준다
        List<String> questions = !questionRows.isEmpty() ? questionRows
                : (p.getQuestion() != null && !p.getQuestion().isBlank() ? List.of(p.getQuestion()) : List.of());

        return ResponseProject.builder()
                .id(p.getId())
                .title(p.getTitle())
                .slogan(p.getSlogan())
                .description(p.getDescription())
                .image(p.getImageUrl())
                .maxParticipants(p.getMaxParticipants())
                .deadline(p.getDeadline())
                .question(p.getQuestion())
                .openTalkUrl(canViewOpenTalk(p, viewerId) ? p.getOpenTalkUrl() : null)
                .likes(p.getLikes())
                .tags(p.getSkills() != null ? p.getSkills() : new ArrayList<>())
                .positions(p.getPositions() != null ? p.getPositions() : new ArrayList<>())
                .author(user != null ? user.getNickname() : "")
                .authorUsername(user != null ? user.getUsername() : "")
                .participants(1)
                .seasonYear(p.getSeasonYear())
                .seasonType(p.getSeasonType())
                .coverColor(p.getCoverColor())
                .resultUrl(p.getResultUrl())
                .completedAt(p.getCompletedAt())
                .questions(questions)
                .build();
    }
}
