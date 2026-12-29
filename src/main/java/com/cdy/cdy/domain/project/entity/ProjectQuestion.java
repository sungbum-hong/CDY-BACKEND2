package com.cdy.cdy.domain.project.entity;

import jakarta.persistence.*;
import lombok.*;

/** 프로젝트 지원 질문 (프로젝트당 최대 3개, sort_order 0부터) */
@Entity
@Table(name = "project_question")
@AllArgsConstructor
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Getter
@Builder
public class ProjectQuestion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "project_id", nullable = false)
    private Long projectId;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder;

    @Column(name = "content", nullable = false, columnDefinition = "TEXT")
    private String content;
}
