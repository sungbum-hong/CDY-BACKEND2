package com.cdy.cdy.domain.project.entity;

import com.cdy.cdy.common.entity.BaseEntity;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

/** 프로젝트 지원 (한 사람은 한 프로젝트에 한 번만 지원) */
@Entity
@Table(name = "project_application",
        uniqueConstraints = @UniqueConstraint(name = "uk_project_application_user", columnNames = {"project_id", "user_id"}))
@AllArgsConstructor
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Getter
@Builder
public class ProjectApplication extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "project_id", nullable = false)
    private Long projectId;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    // 지원한 포지션 (프로젝트에 포지션이 없으면 null)
    @Column(name = "position", length = 50)
    private String position;

    // 지원 메시지 (자기소개 등)
    @Column(name = "message", columnDefinition = "TEXT")
    private String message;

    @Builder.Default
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private ProjectApplicationStatus status = ProjectApplicationStatus.PENDING;

    // 수락/거절한 시각
    @Column(name = "decided_at")
    private LocalDateTime decidedAt;

    @Builder.Default
    @ElementCollection
    @CollectionTable(name = "project_application_answer", joinColumns = @JoinColumn(name = "application_id"))
    @OrderColumn(name = "sort_order")
    private List<ApplicationAnswer> answers = new ArrayList<>();

    public void decide(ProjectApplicationStatus status) {
        this.status = status;
        this.decidedAt = LocalDateTime.now().truncatedTo(ChronoUnit.MICROS);
    }
}
