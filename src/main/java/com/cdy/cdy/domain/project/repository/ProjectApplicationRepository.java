package com.cdy.cdy.domain.project.repository;

import com.cdy.cdy.domain.project.entity.ProjectApplication;
import com.cdy.cdy.domain.project.entity.ProjectApplicationStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface ProjectApplicationRepository extends JpaRepository<ProjectApplication, Long> {

    boolean existsByProjectIdAndUserId(Long projectId, Long userId);

    Optional<ProjectApplication> findByProjectIdAndUserId(Long projectId, Long userId);

    List<ProjectApplication> findAllByProjectIdOrderByCreatedAtDesc(Long projectId);

    List<ProjectApplication> findAllByProjectIdAndStatusOrderByDecidedAtAsc(Long projectId, ProjectApplicationStatus status);

    List<ProjectApplication> findAllByUserIdAndStatusIn(Long userId, Collection<ProjectApplicationStatus> statuses);

    // 프로젝트별 해당 상태 지원 수 (탈퇴 회원 제외) → [projectId, count]
    @Query("""
            SELECT a.projectId, COUNT(a)
            FROM ProjectApplication a, Users u
            WHERE u.id = a.userId
              AND u.isDeleted = FALSE
              AND a.status = :status
              AND a.projectId IN :projectIds
            GROUP BY a.projectId
            """)
    List<Object[]> countByProjectIdsAndStatus(@Param("projectIds") Collection<Long> projectIds,
                                              @Param("status") ProjectApplicationStatus status);
}
