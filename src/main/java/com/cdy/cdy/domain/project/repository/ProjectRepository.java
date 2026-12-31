package com.cdy.cdy.domain.project.repository;

import com.cdy.cdy.domain.project.entity.Project;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ProjectRepository extends JpaRepository<Project, Long> {
    List<Project> findAllByIsDeletedFalseOrderByCreatedAtDesc();
    List<Project> findAllByUserIdAndIsDeletedFalseOrderByCreatedAtDesc(Long userId);

    // 회원 삭제 시 해당 회원의 프로젝트를 일괄 soft delete (삭제 시각도 함께 기록)
    @Modifying
    @Query("""
            UPDATE Project p
            SET p.isDeleted = TRUE, p.deletedAt = LOCAL DATETIME
            WHERE p.userId = :userId
            AND p.isDeleted = FALSE
            """)
    int softDeleteAllByUserId(@Param("userId") Long userId);
}
