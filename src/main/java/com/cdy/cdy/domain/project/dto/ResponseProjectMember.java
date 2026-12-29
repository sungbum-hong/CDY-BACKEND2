package com.cdy.cdy.domain.project.dto;

import lombok.Builder;
import lombok.Getter;

/** 팀원 (팀장 + 수락된 멤버) */
@Getter
@Builder
public class ResponseProjectMember {
    private Long userId;
    private String nickname;
    private String avatar;    // 프로필 이미지 URL (없으면 null)
    private String field;     // 크루 분야 (코딩/디자인/영상편집)
    private String role;      // LEADER | MEMBER
    private String position;  // 멤버가 지원한 포지션 (팀장은 null)
}
