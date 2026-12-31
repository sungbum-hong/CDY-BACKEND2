package com.cdy.cdy.domain.project.service;

import com.cdy.cdy.common.exception.ConflictException;
import com.cdy.cdy.common.exception.ForbiddenException;
import com.cdy.cdy.common.r2.ImageUrlResolver;
import com.cdy.cdy.domain.project.dto.RequestCompleteProject;
import com.cdy.cdy.domain.project.dto.RequestDecideApplication;
import com.cdy.cdy.domain.project.dto.RequestProject;
import com.cdy.cdy.domain.project.dto.RequestProjectApply;
import com.cdy.cdy.domain.project.dto.ResponseMyProjects;
import com.cdy.cdy.domain.project.dto.ResponseProject;
import com.cdy.cdy.domain.project.dto.ResponseProjectApplication;
import com.cdy.cdy.domain.project.dto.ResponseProjectMember;
import com.cdy.cdy.domain.project.entity.ApplicationAnswer;
import com.cdy.cdy.domain.project.entity.Project;
import com.cdy.cdy.domain.project.entity.ProjectApplication;
import com.cdy.cdy.domain.project.entity.ProjectApplicationStatus;
import com.cdy.cdy.domain.project.entity.ProjectQuestion;
import com.cdy.cdy.domain.project.repository.ProjectApplicationRepository;
import com.cdy.cdy.domain.project.repository.ProjectQuestionRepository;
import com.cdy.cdy.domain.project.repository.ProjectRepository;
import com.cdy.cdy.domain.users.entity.Users;
import com.cdy.cdy.domain.users.repository.UserRepository;
import jakarta.persistence.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static com.cdy.cdy.domain.project.entity.ProjectApplicationStatus.ACCEPTED;
import static com.cdy.cdy.domain.project.entity.ProjectApplicationStatus.PENDING;
import static com.cdy.cdy.domain.project.entity.ProjectApplicationStatus.REJECTED;

@Service
@RequiredArgsConstructor
public class ProjectService {

    private static final int MAX_QUESTIONS = 3;
    private static final int MAX_URL_LENGTH = 500;
    private static final int MAX_ANSWER_LENGTH = 2000;
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    private final ProjectRepository projectRepository;
    private final ProjectQuestionRepository projectQuestionRepository;
    private final ProjectApplicationRepository projectApplicationRepository;
    private final UserRepository userRepository;
    private final ImageUrlResolver imageUrlResolver;

    // ───────────────────────── 조회 ─────────────────────────

    // 전체 프로젝트 목록 조회 (공개). viewerUsername은 비로그인이면 null
    public List<ResponseProject> findAll(String viewerUsername) {
        return findAll(viewerUsername, null, null, null);
    }

    /**
     * 목록 조회 + 선택 조건 (파라미터가 모두 null이면 기존과 같은 전체 최신순)
     * - status=RECRUITING: 모집 중(완료·마감 전, 마감일 안 지남)이고 인원이 남은 프로젝트만
     * - sort=deadline: 마감일 가까운 순 (마감일 없는 것은 뒤로, 같으면 최신순) / latest(기본)
     * - size: 최대 개수
     */
    public List<ResponseProject> findAll(String viewerUsername, String status, String sort, Integer size) {
        boolean recruitingOnly = parseStatus(status);
        boolean byDeadline = parseSort(sort);
        if (size != null && (size < 1 || size > 100))
            throw new IllegalArgumentException("size는 1~100 사이여야 합니다.");

        List<Project> projects = projectRepository.findAllByIsDeletedFalseOrderByCreatedAtDesc();
        if (recruitingOnly) {
            LocalDate today = LocalDate.now(KST);
            projects = projects.stream().filter(p -> p.isRecruiting(today)).toList();
        }
        Long viewerId = findViewerId(viewerUsername);
        Stream<ResponseProject> responses = toResponses(projects, viewerId, findAcceptedProjectIds(viewerId)).stream();

        if (recruitingOnly)
            responses = responses.filter(r -> r.getMaxParticipants() == null || r.getParticipants() < r.getMaxParticipants());
        // 정렬은 안정 정렬이라 마감일이 같으면 원래 순서(최신순)가 유지된다
        if (byDeadline)
            responses = responses.sorted(Comparator.comparing(
                    (ResponseProject r) -> r.getDeadline() == null || r.getDeadline().isBlank() ? null : r.getDeadline(),
                    Comparator.nullsLast(Comparator.naturalOrder())));
        if (size != null) responses = responses.limit(size);
        return responses.toList();
    }

    private boolean parseStatus(String status) {
        if (status == null || status.isBlank()) return false;
        if (status.equalsIgnoreCase("RECRUITING")) return true;
        throw new IllegalArgumentException("status는 RECRUITING만 지원합니다.");
    }

    private boolean parseSort(String sort) {
        if (sort == null || sort.isBlank() || sort.equalsIgnoreCase("latest")) return false;
        if (sort.equalsIgnoreCase("deadline")) return true;
        throw new IllegalArgumentException("sort는 latest 또는 deadline이어야 합니다.");
    }

    // 상세 조회 (팀원 목록 · 내 지원 상태 포함). viewerUsername은 비로그인이면 null
    @Transactional(readOnly = true)
    public ResponseProject findById(Long id, String viewerUsername) {
        return toDetail(findActiveProject(id), findViewerId(viewerUsername));
    }

    // 마이페이지 프로젝트 목록: 내가 만든 프로젝트 + 수락된 프로젝트(진행/완료), 대기 중인 지원(신청)
    @Transactional(readOnly = true)
    public ResponseMyProjects findMine(String username) {
        Users user = findUser(username);
        List<Project> created = projectRepository.findAllByUserIdAndIsDeletedFalseOrderByCreatedAtDesc(user.getId());

        List<ProjectApplication> myApplications =
                projectApplicationRepository.findAllByUserIdAndStatusIn(user.getId(), List.of(PENDING, ACCEPTED));
        Map<Long, Project> appliedProjects = projectRepository.findAllById(
                        myApplications.stream().map(ProjectApplication::getProjectId).toList()).stream()
                .filter(p -> !p.getIsDeleted())
                .collect(Collectors.toMap(Project::getId, Function.identity()));

        Set<Long> acceptedIds = myApplications.stream()
                .filter(a -> a.getStatus() == ACCEPTED).map(ProjectApplication::getProjectId)
                .collect(Collectors.toSet());
        List<Project> member = appliedProjects.values().stream().filter(p -> acceptedIds.contains(p.getId())).toList();
        List<Project> pending = appliedProjects.values().stream().filter(p -> !acceptedIds.contains(p.getId())).toList();

        // 만든 프로젝트 + 팀원으로 참여한 프로젝트 → 진행/완료, 최신 생성순
        List<Project> mine = Stream.concat(created.stream(), member.stream())
                .sorted(Comparator.comparing(Project::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
        Set<Long> openTalkVisible = Stream.concat(created.stream(), member.stream()).map(Project::getId).collect(Collectors.toSet());

        Map<Long, ResponseProject> responses = new LinkedHashMap<>();
        toResponses(Stream.concat(mine.stream(), pending.stream()).toList(), user.getId(), openTalkVisible)
                .forEach(r -> responses.put(r.getId(), r));

        List<ResponseProject> ongoing = mine.stream().filter(p -> p.getCompletedAt() == null).map(p -> responses.get(p.getId())).toList();
        List<ResponseProject> completed = mine.stream().filter(p -> p.getCompletedAt() != null).map(p -> responses.get(p.getId())).toList();
        List<ResponseProject> applied = pending.stream()
                .sorted(Comparator.comparing(Project::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .map(p -> responses.get(p.getId())).toList();
        // 좋아요 테이블이 생기면 여기서 채운다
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

    // ───────────────────────── 생성 · 수정 · 상태 변경 ─────────────────────────

    // 프로젝트 생성
    @Transactional
    public void create(String username, RequestProject dto) {
        Users user = findUser(username);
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
        return toDetail(project, project.getUserId());
    }

    // 모집 마감 (팀장만, 이미 마감했으면 그대로)
    @Transactional
    public ResponseProject close(String username, Long projectId) {
        Project project = findOwnedProject(username, projectId, "작성자만 모집을 마감할 수 있습니다.");
        project.close();
        return toDetail(project, project.getUserId());
    }

    /**
     * 프로젝트 삭제 (팀장만). 행을 지우지 않고 deleted_at을 기록한다 — 신청·팀원 데이터도 그대로 남는다.
     * 없거나 이미 삭제 404 / 팀장 아님 403 / 완료한 프로젝트 409
     */
    @Transactional
    public void delete(String username, Long projectId) {
        Users user = findUser(username);
        Project project = findActiveProject(projectId);
        if (!project.getUserId().equals(user.getId()))
            throw new ForbiddenException("팀장만 프로젝트를 삭제할 수 있어요.");
        if (project.getCompletedAt() != null)
            throw new ConflictException("완료한 프로젝트는 삭제할 수 없어요");
        project.delete();
    }

    // ───────────────────────── 지원 ─────────────────────────

    // 프로젝트 지원 (팀장이 아닌 로그인 회원, 한 번만)
    @Transactional
    public ResponseProjectApplication apply(String username, Long projectId, RequestProjectApply dto) {
        Users user = findUser(username);
        Project project = findActiveProject(projectId);

        if (project.getUserId().equals(user.getId()))
            throw new IllegalArgumentException("내 프로젝트에는 지원할 수 없어요.");
        if (!project.isRecruiting(LocalDate.now(KST)))
            throw new IllegalArgumentException("모집이 마감된 프로젝트예요.");
        if (isTeamFull(project))
            throw new IllegalArgumentException("모집 인원이 다 찼어요.");
        if (projectApplicationRepository.existsByProjectIdAndUserId(projectId, user.getId()))
            throw new IllegalArgumentException("이미 지원한 프로젝트예요.");

        String position = dto != null && dto.getPosition() != null ? dto.getPosition().trim() : null;
        List<String> positions = project.getPositions() != null ? project.getPositions() : List.of();
        if (!positions.isEmpty() && (position == null || !positions.contains(position)))
            throw new IllegalArgumentException("지원할 포지션을 골라 주세요.");
        if (positions.isEmpty()) position = null;

        // 지원 시점의 질문 문구와 답변을 함께 저장
        List<String> questions = effectiveQuestions(project, findQuestionContents(projectId));
        List<String> rawAnswers = dto != null && dto.getAnswers() != null ? dto.getAnswers() : List.of();
        List<ApplicationAnswer> answers = IntStream.range(0, questions.size())
                .mapToObj(i -> new ApplicationAnswer(questions.get(i),
                        limitText(i < rawAnswers.size() ? rawAnswers.get(i) : null, "답변")))
                .toList();

        ProjectApplication application = projectApplicationRepository.save(ProjectApplication.builder()
                .projectId(projectId)
                .userId(user.getId())
                .position(position)
                .message(limitText(dto != null ? dto.getMessage() : null, "지원 메시지"))
                .answers(new ArrayList<>(answers))
                .build());
        return toApplicationResponse(application, user);
    }

    // 신청자 목록 (팀장만). 최근 신청순, 탈퇴 회원 제외
    @Transactional(readOnly = true)
    public List<ResponseProjectApplication> findApplications(String username, Long projectId) {
        findOwnedProject(username, projectId, "작성자만 신청자를 볼 수 있습니다.");
        List<ProjectApplication> applications = projectApplicationRepository.findAllByProjectIdOrderByCreatedAtDesc(projectId);
        Map<Long, Users> users = findActiveUsers(applications.stream().map(ProjectApplication::getUserId).toList());
        return applications.stream()
                .filter(a -> users.containsKey(a.getUserId()))
                .map(a -> toApplicationResponse(a, users.get(a.getUserId())))
                .toList();
    }

    // 신청 수락/거절 (팀장만, 대기 중인 신청 한 번만)
    @Transactional
    public ResponseProjectApplication decide(String username, Long projectId, Long applicationId, RequestDecideApplication dto) {
        Project project = findOwnedProject(username, projectId, "작성자만 신청을 처리할 수 있습니다.");
        ProjectApplicationStatus status = dto != null ? dto.getStatus() : null;
        if (status != ACCEPTED && status != REJECTED)
            throw new IllegalArgumentException("status는 ACCEPTED 또는 REJECTED여야 합니다.");

        ProjectApplication application = projectApplicationRepository.findById(applicationId)
                .filter(a -> a.getProjectId().equals(projectId))
                .orElseThrow(() -> new EntityNotFoundException("존재하지 않는 신청"));
        if (application.getStatus() != PENDING)
            throw new IllegalArgumentException("이미 처리한 신청이에요.");
        if (status == ACCEPTED && isTeamFull(project))
            throw new IllegalArgumentException("모집 인원이 다 찼어요.");

        application.decide(status);
        Users applicant = userRepository.findById(application.getUserId())
                .orElseThrow(() -> new EntityNotFoundException("존재하지 않는 사용자"));
        return toApplicationResponse(application, applicant);
    }

    // ───────────────────────── 내부 도우미 ─────────────────────────

    private Users findUser(String username) {
        return userRepository.findByUsername(username)
                .orElseThrow(() -> new UsernameNotFoundException("존재하지 않는 사용자"));
    }

    private Project findActiveProject(Long projectId) {
        Project p = projectRepository.findById(projectId)
                .orElseThrow(() -> new EntityNotFoundException("존재하지 않는 프로젝트"));
        if (p.getIsDeleted()) throw new EntityNotFoundException("삭제된 프로젝트");
        return p;
    }

    private Project findOwnedProject(String username, Long projectId, String notOwnerMessage) {
        Users user = findUser(username);
        Project project = findActiveProject(projectId);
        if (!project.getUserId().equals(user.getId()))
            throw new IllegalArgumentException(notOwnerMessage);
        return project;
    }

    private Long findViewerId(String viewerUsername) {
        if (viewerUsername == null) return null;
        return userRepository.findByUsername(viewerUsername).map(Users::getId).orElse(null);
    }

    // 탈퇴하지 않은 회원만 id → Users
    private Map<Long, Users> findActiveUsers(Collection<Long> userIds) {
        if (userIds.isEmpty()) return Map.of();
        return userRepository.findAllById(userIds).stream()
                .filter(u -> !Boolean.TRUE.equals(u.getIsDeleted()))
                .collect(Collectors.toMap(Users::getId, Function.identity()));
    }

    // 로그인한 사람이 팀원으로 수락된 프로젝트 id
    private Set<Long> findAcceptedProjectIds(Long viewerId) {
        if (viewerId == null) return Set.of();
        return projectApplicationRepository.findAllByUserIdAndStatusIn(viewerId, List.of(ACCEPTED)).stream()
                .map(ProjectApplication::getProjectId)
                .collect(Collectors.toSet());
    }

    // 프로젝트 id → 수락된 멤버 수 (탈퇴 회원 제외)
    private Map<Long, Long> findAcceptedCounts(List<Long> projectIds) {
        if (projectIds.isEmpty()) return Map.of();
        return projectApplicationRepository.countByProjectIdsAndStatus(projectIds, ACCEPTED).stream()
                .collect(Collectors.toMap(row -> (Long) row[0], row -> (Long) row[1]));
    }

    // 팀장 포함 인원이 모집 인원에 도달했는지
    private boolean isTeamFull(Project project) {
        if (project.getMaxParticipants() == null) return false;
        long accepted = findAcceptedCounts(List.of(project.getId())).getOrDefault(project.getId(), 0L);
        return 1 + accepted >= project.getMaxParticipants();
    }

    /**
     * 오픈톡 링크 공개 대상: 프로젝트 생성자 + 수락된 멤버.
     * (프론트 화면에는 더 이상 노출하지 않지만 API 규칙은 유지)
     */
    private boolean canViewOpenTalk(Project project, Long viewerId, Set<Long> viewerMemberOf) {
        if (viewerId == null) return false;
        return viewerId.equals(project.getUserId()) || viewerMemberOf.contains(project.getId());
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

    // project_question이 비어 있으면 기존 단일 질문을 questions[0]으로
    private List<String> effectiveQuestions(Project p, List<String> questionRows) {
        if (!questionRows.isEmpty()) return questionRows;
        return p.getQuestion() != null && !p.getQuestion().isBlank() ? List.of(p.getQuestion()) : List.of();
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

    private String limitText(String text, String label) {
        if (text == null || text.isBlank()) return null;
        String trimmed = text.trim();
        if (trimmed.length() > MAX_ANSWER_LENGTH)
            throw new IllegalArgumentException(label + "은 " + MAX_ANSWER_LENGTH + "자 이하로 써 주세요.");
        return trimmed;
    }

    private String avatarOf(Users user) {
        return user.getProfileImageKey() != null
                ? imageUrlResolver.toPresignedUrl(user.getProfileImageKey())
                : user.getProfileImageUrl();
    }

    private String fieldOf(Users user) {
        return user.getUserCategory() != null ? user.getUserCategory().getDescription() : null;
    }

    // 목록용 응답들 (작성자·질문·인원 수를 한 번에 조회)
    private List<ResponseProject> toResponses(List<Project> projects, Long viewerId, Set<Long> openTalkVisible) {
        List<Long> projectIds = projects.stream().map(Project::getId).toList();
        Map<Long, Users> userMap = userRepository.findAllById(
                        projects.stream().map(Project::getUserId).distinct().toList()).stream()
                .collect(Collectors.toMap(Users::getId, Function.identity()));
        Map<Long, List<String>> questionMap = findQuestionMap(projectIds);
        Map<Long, Long> acceptedCounts = findAcceptedCounts(projectIds);

        return projects.stream()
                .map(p -> toResponse(p, userMap.get(p.getUserId()),
                        questionMap.getOrDefault(p.getId(), List.of()),
                        1 + acceptedCounts.getOrDefault(p.getId(), 0L).intValue(),
                        canViewOpenTalk(p, viewerId, openTalkVisible), viewerId))
                .toList();
    }

    // 상세 응답: 팀원 목록(팀장 + 수락 순) · 내 지원 상태
    private ResponseProject toDetail(Project p, Long viewerId) {
        Users leader = userRepository.findById(p.getUserId()).orElse(null);
        List<ProjectApplication> accepted = projectApplicationRepository.findAllByProjectIdAndStatusOrderByDecidedAtAsc(p.getId(), ACCEPTED);
        Map<Long, Users> memberUsers = findActiveUsers(accepted.stream().map(ProjectApplication::getUserId).toList());

        List<ProjectApplication> activeAccepted = accepted.stream()
                .filter(a -> memberUsers.containsKey(a.getUserId()))
                .toList();

        List<ResponseProjectMember> members = new ArrayList<>();
        if (leader != null) members.add(toMember(leader, "LEADER", null));
        activeAccepted.forEach(a -> members.add(toMember(memberUsers.get(a.getUserId()), "MEMBER", a.getPosition())));

        boolean isMember = viewerId != null && accepted.stream().anyMatch(a -> a.getUserId().equals(viewerId));
        ProjectApplicationStatus myStatus = viewerId == null || viewerId.equals(p.getUserId()) ? null
                : projectApplicationRepository.findByProjectIdAndUserId(p.getId(), viewerId)
                        .map(ProjectApplication::getStatus).orElse(null);

        // 대기 중인 신청자 수는 팀장에게만 (신청자 목록과 같이 탈퇴 회원 제외)
        boolean isLeader = viewerId != null && viewerId.equals(p.getUserId());
        Integer pendingCount = isLeader
                ? projectApplicationRepository.countByProjectIdsAndStatus(List.of(p.getId()), PENDING).stream()
                        .mapToInt(row -> ((Long) row[1]).intValue()).sum()
                : null;

        return toResponse(p, leader, findQuestionContents(p.getId()), Math.max(members.size(), 1),
                canViewOpenTalk(p, viewerId, isMember ? Set.of(p.getId()) : Set.of()), viewerId)
                .toBuilder()
                .members(members)
                .myApplicationStatus(myStatus)
                .acceptedMemberCount(activeAccepted.size())
                .pendingApplicationCount(pendingCount)
                .build();
    }

    private ResponseProjectMember toMember(Users user, String role, String position) {
        return ResponseProjectMember.builder()
                .userId(user.getId())
                .nickname(user.getNickname())
                .avatar(avatarOf(user))
                .field(fieldOf(user))
                .role(role)
                .position(position)
                .build();
    }

    private ResponseProjectApplication toApplicationResponse(ProjectApplication a, Users user) {
        return ResponseProjectApplication.builder()
                .id(a.getId())
                .userId(a.getUserId())
                .nickname(user.getNickname())
                .avatar(avatarOf(user))
                .field(fieldOf(user))
                .position(a.getPosition())
                .message(a.getMessage())
                .answers(a.getAnswers().stream()
                        .filter(Objects::nonNull)
                        .map(ans -> new ResponseProjectApplication.Answer(ans.getQuestion(), ans.getAnswer()))
                        .toList())
                .status(a.getStatus())
                .createdAt(a.getCreatedAt())
                .decidedAt(a.getDecidedAt())
                .build();
    }

    // viewerId: 로그인한 사람 (비로그인이면 null) — 팀장 여부 표시용
    private ResponseProject toResponse(Project p, Users user, List<String> questionRows, int participants,
                                       boolean showOpenTalk, Long viewerId) {
        return ResponseProject.builder()
                .id(p.getId())
                .title(p.getTitle())
                .slogan(p.getSlogan())
                .description(p.getDescription())
                .image(p.getImageUrl())
                .maxParticipants(p.getMaxParticipants())
                .deadline(p.getDeadline())
                .question(p.getQuestion())
                .openTalkUrl(showOpenTalk ? p.getOpenTalkUrl() : null)
                .likes(p.getLikes())
                .tags(p.getSkills() != null ? p.getSkills() : new ArrayList<>())
                .positions(p.getPositions() != null ? p.getPositions() : new ArrayList<>())
                .author(user != null ? user.getNickname() : "")
                .authorUsername(user != null ? user.getUsername() : "")
                .participants(participants)
                .seasonYear(p.getSeasonYear())
                .seasonType(p.getSeasonType())
                .coverColor(p.getCoverColor())
                .resultUrl(p.getResultUrl())
                .completedAt(p.getCompletedAt())
                .questions(effectiveQuestions(p, questionRows))
                .closedAt(p.getClosedAt())
                .isLeader(viewerId != null && viewerId.equals(p.getUserId()))
                .build();
    }
}
