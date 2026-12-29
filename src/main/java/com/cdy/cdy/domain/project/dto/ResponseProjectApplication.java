package com.cdy.cdy.domain.project.dto;

import com.cdy.cdy.domain.project.entity.ProjectApplicationStatus;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.List;

/** 신청자 목록 / 지원 결과 */
@Getter
@Builder
public class ResponseProjectApplication {
    private Long id;
    private Long userId;
    private String nickname;
    private String avatar;          // 프로필 이미지 URL (없으면 null)
    private String field;           // 크루 분야 (코딩/디자인/영상편집)
    private String position;        // 지원한 포지션
    private String message;         // 지원 메시지
    private List<Answer> answers;   // 지원 시점 질문 + 답변
    private ProjectApplicationStatus status;
    private LocalDateTime createdAt; // 신청일
    private LocalDateTime decidedAt;

    public record Answer(String question, String answer) {}
}
