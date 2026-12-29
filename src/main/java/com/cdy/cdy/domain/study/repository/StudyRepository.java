package com.cdy.cdy.domain.study.repository;

import com.cdy.cdy.domain.study.entity.Study;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

@Repository
public interface StudyRepository extends JpaRepository<Study,Long> {


    @Query("""
            SELECT COUNT(s)
            FROM Study s
            WHERE s.userId = :userId
            AND s.isDeleted = FALSE
            """)
    Long findTotalCountByUserId(@Param("userId") Long userId);

    // 회원 삭제 시 해당 회원의 스터디를 일괄 soft delete
    @Modifying
    @Query("""
            UPDATE Study s
            SET s.isDeleted = TRUE
            WHERE s.userId = :userId
            AND s.isDeleted = FALSE
            """)
    int softDeleteAllByUserId(@Param("userId") Long userId);

}
