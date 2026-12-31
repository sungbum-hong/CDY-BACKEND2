package com.cdy.cdy.domain.project;

import com.cdy.cdy.common.exception.ConflictException;
import com.cdy.cdy.common.exception.ForbiddenException;
import com.cdy.cdy.domain.project.dto.RequestDecideApplication;
import com.cdy.cdy.domain.project.dto.RequestProject;
import com.cdy.cdy.domain.project.dto.RequestProjectApply;
import com.cdy.cdy.domain.project.dto.ResponseMyProjects;
import com.cdy.cdy.domain.project.dto.ResponseProject;
import com.cdy.cdy.domain.project.dto.ResponseProjectApplication;
import com.cdy.cdy.domain.project.entity.Project;
import com.cdy.cdy.domain.project.entity.ProjectApplicationStatus;
import com.cdy.cdy.domain.project.repository.ProjectApplicationRepository;
import com.cdy.cdy.domain.project.repository.ProjectRepository;
import com.cdy.cdy.domain.project.service.ProjectService;
import com.cdy.cdy.domain.users.entity.Users;
import com.cdy.cdy.domain.users.repository.UserRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 프로젝트 삭제: 팀장만 · 완료 전만 · 행은 남기고 deleted_at 기록 · 이후 모든 조회와 변경에서 제외.
 * H2(test 프로필)에 실제로 저장해서 확인한다. 같은 H2를 다른 테스트와 공유하므로 이름은 매번 새로 만든다.
 */
@SpringBootTest(properties = {
        "jwt.secret=test-secret-key-for-project-delete-0123456789",
        "jwt.accessTokenExpiresIn=3600000",
        "jwt.refreshTokenExpiresIn=604800000",
        "storage.bucket=test",
        "storage.accessKey=test",
        "storage.secretKey=test",
        "storage.endpoint=http://localhost:9",
        "storage.region=auto",
        "storage.presignSecond=300",
})
@ActiveProfiles("test")
@Transactional
class ProjectDeleteTest {

    // test 프로필에서는 R2Config(@Profile("!test"))가 빠지므로 이미지 저장소 빈은 목으로 채운다
    @MockitoBean
    S3Client s3Client;

    @MockitoBean
    S3Presigner s3Presigner;

    @Autowired ProjectService projectService;
    @Autowired ProjectRepository projectRepository;
    @Autowired ProjectApplicationRepository projectApplicationRepository;
    @Autowired UserRepository userRepository;
    @Autowired EntityManager entityManager;

    Users leader;
    Users member;
    Users applicant;
    Users stranger;

    @BeforeEach
    void setUp() {
        leader = newUser("leader");
        member = newUser("member");
        applicant = newUser("applicant");
        stranger = newUser("stranger");
    }

    @Test
    @DisplayName("팀장이 삭제하면 deleted_at이 기록되고, 신청·팀원 데이터는 그대로 남는다")
    void leaderDeletes() {
        Long id = createProjectWithTeam();

        projectService.delete(leader.getUsername(), id);

        Project deleted = projectRepository.findById(id).orElseThrow();
        assertThat(deleted.getIsDeleted()).isTrue();
        assertThat(deleted.getDeletedAt()).isNotNull();
        assertThat(projectApplicationRepository.findAllByProjectIdOrderByCreatedAtDesc(id)).hasSize(2);
    }

    @Test
    @DisplayName("삭제된 프로젝트는 목록·상세·마이페이지(개수 포함)에서 빠진다")
    void deletedProjectHiddenEverywhere() {
        Long id = createProjectWithTeam();
        projectService.delete(leader.getUsername(), id);

        assertThat(projectService.findAll(null)).extracting(ResponseProject::getId).doesNotContain(id);
        assertThat(projectService.findAll(null, "RECRUITING", "deadline", 100)).extracting(ResponseProject::getId).doesNotContain(id);
        assertThatThrownBy(() -> projectService.findById(id, null)).isInstanceOf(EntityNotFoundException.class);

        // 팀장 · 팀원 · 대기 중인 신청자 모두의 마이페이지에서 사라지고 개수도 0
        for (Users u : List.of(leader, member, applicant)) {
            ResponseMyProjects mine = projectService.findMine(u.getUsername());
            assertThat(mine.getCounts().getAll()).isZero();
            assertThat(mine.getOngoing()).isEmpty();
            assertThat(mine.getApplied()).isEmpty();
        }
    }

    @Test
    @DisplayName("삭제된 프로젝트에는 지원·수락/거절·수정·마감·완료·신청자 조회·재삭제가 모두 404")
    void deletedProjectRejectsChanges() {
        Long id = createProjectWithTeam();
        Long pendingId = projectApplicationRepository.findAllByProjectIdOrderByCreatedAtDesc(id).stream()
                .filter(a -> a.getStatus() == ProjectApplicationStatus.PENDING).findFirst().orElseThrow().getId();
        projectService.delete(leader.getUsername(), id);

        assertThatThrownBy(() -> projectService.apply(stranger.getUsername(), id, new RequestProjectApply()))
                .isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> projectService.decide(leader.getUsername(), id, pendingId, decision(ProjectApplicationStatus.ACCEPTED)))
                .isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> projectService.update(leader.getUsername(), id, projectRequest("수정")))
                .isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> projectService.close(leader.getUsername(), id)).isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> projectService.complete(leader.getUsername(), id, null)).isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> projectService.findApplications(leader.getUsername(), id)).isInstanceOf(EntityNotFoundException.class);
        assertThatThrownBy(() -> projectService.delete(leader.getUsername(), id)).isInstanceOf(EntityNotFoundException.class);
    }

    @Test
    @DisplayName("팀장이 아니면(팀원 포함) 403, 프로젝트는 그대로")
    void nonLeaderForbidden() {
        Long id = createProjectWithTeam();

        assertThatThrownBy(() -> projectService.delete(member.getUsername(), id)).isInstanceOf(ForbiddenException.class);
        assertThatThrownBy(() -> projectService.delete(stranger.getUsername(), id)).isInstanceOf(ForbiddenException.class);
        assertThat(projectRepository.findById(id).orElseThrow().getIsDeleted()).isFalse();
    }

    @Test
    @DisplayName("완료한 프로젝트는 409와 안내 문구")
    void completedConflict() {
        Long id = createProject();
        projectService.complete(leader.getUsername(), id, null);

        assertThatThrownBy(() -> projectService.delete(leader.getUsername(), id))
                .isInstanceOf(ConflictException.class)
                .hasMessage("완료한 프로젝트는 삭제할 수 없어요");
        assertThat(projectRepository.findById(id).orElseThrow().getDeletedAt()).isNull();
    }

    @Test
    @DisplayName("상세: 수락된 팀원 수(팀장 제외)는 모두에게, 대기 신청자 수는 팀장에게만 + 팀장 여부")
    void detailCounts() {
        Long id = createProjectWithTeam();

        ResponseProject byLeader = projectService.findById(id, leader.getUsername());
        assertThat(byLeader.getAcceptedMemberCount()).isEqualTo(1);
        assertThat(byLeader.getPendingApplicationCount()).isEqualTo(1);
        assertThat(byLeader.getIsLeader()).isTrue();

        ResponseProject byMember = projectService.findById(id, member.getUsername());
        assertThat(byMember.getAcceptedMemberCount()).isEqualTo(1);
        assertThat(byMember.getPendingApplicationCount()).isNull();
        assertThat(byMember.getIsLeader()).isFalse();

        ResponseProject anonymous = projectService.findById(id, null);
        assertThat(anonymous.getPendingApplicationCount()).isNull();
        assertThat(anonymous.getIsLeader()).isFalse();
    }

    @Test
    @DisplayName("마이페이지 목록: 내가 만든 카드만 isLeader=true")
    void myListMarksLeader() {
        Long id = createProjectWithTeam();

        assertThat(projectService.findMine(leader.getUsername()).getOngoing())
                .filteredOn(p -> p.getId().equals(id)).singleElement()
                .extracting(ResponseProject::getIsLeader).isEqualTo(true);
        assertThat(projectService.findMine(member.getUsername()).getOngoing())
                .filteredOn(p -> p.getId().equals(id)).singleElement()
                .extracting(ResponseProject::getIsLeader).isEqualTo(false);
        assertThat(projectService.findMine(applicant.getUsername()).getApplied())
                .filteredOn(p -> p.getId().equals(id)).singleElement()
                .extracting(ResponseProject::getIsLeader).isEqualTo(false);
    }

    @Test
    @DisplayName("회원 삭제 연쇄 soft delete도 deleted_at을 함께 기록한다")
    void userCascadeRecordsDeletedAt() {
        Long id = createProject();

        assertThat(projectRepository.softDeleteAllByUserId(leader.getId())).isEqualTo(1);
        entityManager.clear(); // 벌크 UPDATE는 영속성 컨텍스트를 거치지 않는다

        Project deleted = projectRepository.findById(id).orElseThrow();
        assertThat(deleted.getIsDeleted()).isTrue();
        assertThat(deleted.getDeletedAt()).isNotNull();
    }

    // ── 도우미 ──

    /** 팀장 + 수락된 팀원 1명 + 대기 중인 신청자 1명 */
    private Long createProjectWithTeam() {
        Long id = createProject();
        ResponseProjectApplication accepted = projectService.apply(member.getUsername(), id, new RequestProjectApply());
        projectService.decide(leader.getUsername(), id, accepted.getId(), decision(ProjectApplicationStatus.ACCEPTED));
        projectService.apply(applicant.getUsername(), id, new RequestProjectApply());
        return id;
    }

    private Long createProject() {
        projectService.create(leader.getUsername(), projectRequest("삭제 테스트"));
        return projectRepository.findAllByUserIdAndIsDeletedFalseOrderByCreatedAtDesc(leader.getId()).get(0).getId();
    }

    private Users newUser(String prefix) {
        String key = prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
        return userRepository.save(Users.builder()
                .username(key + "@example.com").nickname(key).password("x")
                .name("테스터").phoneNumber("010-0000-0000")
                .build());
    }

    private static RequestProject projectRequest(String title) {
        RequestProject dto = new RequestProject();
        ReflectionTestUtils.setField(dto, "title", title);
        ReflectionTestUtils.setField(dto, "maxParticipants", 4);
        return dto;
    }

    private static RequestDecideApplication decision(ProjectApplicationStatus status) {
        RequestDecideApplication dto = new RequestDecideApplication();
        ReflectionTestUtils.setField(dto, "status", status);
        return dto;
    }
}
