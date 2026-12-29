package com.cdy.cdy.domain.project.dto;

import lombok.Builder;
import lombok.Getter;

import java.util.List;

/**
 * 마이페이지 프로젝트 목록.
 * applied(신청) / liked(관심)는 지원·좋아요 데이터가 아직 없어 항상 빈 목록이다.
 */
@Getter
@Builder
public class ResponseMyProjects {
    private Counts counts;
    private List<ResponseProject> ongoing;    // 내가 만든 프로젝트 중 미완료
    private List<ResponseProject> applied;
    private List<ResponseProject> completed;  // 내가 만든 프로젝트 중 완료
    private List<ResponseProject> liked;

    @Getter
    @Builder
    public static class Counts {
        private int all;        // 위 목록 합집합의 프로젝트 수 (중복 제외)
        private int ongoing;
        private int applied;
        private int completed;
        private int liked;
    }
}
