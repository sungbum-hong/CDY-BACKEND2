package com.cdy.cdy.domain.project.repository;

import com.cdy.cdy.domain.project.entity.ProjectQuestion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;

@Repository
public interface ProjectQuestionRepository extends JpaRepository<ProjectQuestion, Long> {

    List<ProjectQuestion> findAllByProjectIdOrderBySortOrderAsc(Long projectId);

    List<ProjectQuestion> findAllByProjectIdInOrderBySortOrderAsc(Collection<Long> projectIds);

    @Modifying
    @Query("""
            DELETE FROM ProjectQuestion q
            WHERE q.projectId = :projectId
            """)
    void deleteAllByProjectId(@Param("projectId") Long projectId);
}
