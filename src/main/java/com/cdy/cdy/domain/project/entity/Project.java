package com.cdy.cdy.domain.project.entity;

import com.cdy.cdy.common.entity.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "project")
@AllArgsConstructor
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Getter
@Builder
public class Project extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "title", nullable = false)
    private String title;

    @Column(name = "slogan")
    private String slogan;

    @Column(name = "description", columnDefinition = "LONGTEXT")
    private String description;

    @Column(name = "image_url", length = 500)
    private String imageUrl;

    @Column(name = "max_participants")
    private Integer maxParticipants;

    @Column(name = "deadline")
    private String deadline;

    @Column(name = "question", columnDefinition = "TEXT")
    private String question;

    @Column(name = "open_talk_url", length = 500)
    private String openTalkUrl;

    @Builder.Default
    @Column(name = "likes")
    private Integer likes = 0;

    @Builder.Default
    @Column(name = "is_deleted")
    private Boolean isDeleted = false;

    // 모집 시즌 (예: 2027 + FIRST_HALF)
    @Column(name = "season_year")
    private Integer seasonYear;

    @Enumerated(EnumType.STRING)
    @Column(name = "season_type")
    private SeasonType seasonType;

    // 대표 이미지가 없을 때 쓰는 기본 커버 색
    @Enumerated(EnumType.STRING)
    @Column(name = "cover_color", columnDefinition = "VARCHAR(20)")
    private CoverColor coverColor;

    // 완료 시 등록하는 결과물 링크
    @Column(name = "result_url", length = 500)
    private String resultUrl;

    // 완료 처리 시각 (null이면 진행 중)
    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    // 팀장이 모집을 직접 마감한 시각 (null이면 마감일 전까지 모집 중)
    @Column(name = "closed_at")
    private LocalDateTime closedAt;

    // 삭제 시각 (null이면 삭제 안 됨). 행은 지우지 않고 is_deleted와 함께 기록해 둔다
    @Column(name = "deleted_at")
    private LocalDateTime deletedAt;

    @Builder.Default
    @ElementCollection
    @CollectionTable(name = "project_skill", joinColumns = @JoinColumn(name = "project_id"))
    @Column(name = "skill")
    private List<String> skills = new ArrayList<>();

    @Builder.Default
    @ElementCollection
    @CollectionTable(name = "project_position", joinColumns = @JoinColumn(name = "project_id"))
    @Column(name = "position_name")
    private List<String> positions = new ArrayList<>();

    public void update(String title, String slogan, String description, String imageUrl,
                       Integer maxParticipants, String deadline, String question,
                       String openTalkUrl, List<String> skills, List<String> positions) {
        this.title = title;
        this.slogan = slogan;
        this.description = description;
        // null이면 유지, 빈 문자열이면 대표 이미지 삭제
        if (imageUrl != null) this.imageUrl = imageUrl.isBlank() ? null : imageUrl;
        if (maxParticipants != null) this.maxParticipants = maxParticipants;
        this.deadline = deadline;
        this.question = question;
        // 오픈톡 링크는 프로젝트 폼에서 빠져 더 이상 보내지 않으므로 null이면 기존 값 유지
        if (openTalkUrl != null) this.openTalkUrl = openTalkUrl;
        this.skills.clear();
        this.skills.addAll(skills);
        this.positions.clear();
        this.positions.addAll(positions);
    }

    // 시즌/커버 색은 기존 클라이언트가 보내지 않아도 지워지지 않도록 null이면 유지
    public void updateSeason(Integer seasonYear, SeasonType seasonType, CoverColor coverColor) {
        if (seasonYear != null) this.seasonYear = seasonYear;
        if (seasonType != null) this.seasonType = seasonType;
        if (coverColor != null) this.coverColor = coverColor;
    }

    // project_question을 쓰면서도 기존 단일 question 컬럼을 첫 번째 질문과 맞춰 둔다
    public void changeLegacyQuestion(String question) {
        this.question = question;
    }

    // 다시 호출하면 결과물 링크만 바뀌고 최초 완료 시각은 유지.
    // DB(datetime(6))가 마이크로초로 반올림하므로 미리 잘라 둬야 완료 응답과 이후 조회 값이 같다
    public void complete(String resultUrl) {
        this.resultUrl = resultUrl;
        if (this.completedAt == null) this.completedAt = LocalDateTime.now().truncatedTo(ChronoUnit.MICROS);
    }

    // 이미 마감했으면 최초 마감 시각 유지
    public void close() {
        if (this.closedAt == null) this.closedAt = LocalDateTime.now().truncatedTo(ChronoUnit.MICROS);
    }

    /** 지원을 받을 수 있는지: 완료·마감 전이고 마감일(오늘 포함)이 지나지 않았을 때 */
    public boolean isRecruiting(LocalDate today) {
        if (completedAt != null || closedAt != null) return false;
        return deadline == null || deadline.isBlank() || deadline.compareTo(today.toString()) >= 0;
    }

    // 신청·팀원 등 연결된 데이터는 그대로 두고 표시만 한다 (조회는 전부 is_deleted로 거른다)
    public void delete() {
        this.isDeleted = true;
        if (this.deletedAt == null) this.deletedAt = LocalDateTime.now().truncatedTo(ChronoUnit.MICROS);
    }
}
