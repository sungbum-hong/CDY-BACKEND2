package com.cdy.cdy.domain.project.dto;

import com.cdy.cdy.domain.project.entity.CoverColor;
import com.cdy.cdy.domain.project.entity.ProjectApplicationStatus;
import com.cdy.cdy.domain.project.entity.SeasonType;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.List;

@Getter
@Builder(toBuilder = true)
public class ResponseProject {
    private Long id;
    private String title;
    private String slogan;
    private String description;
    private String image;
    private Integer maxParticipants;
    private String deadline;
    private String question;
    private String openTalkUrl;      // 생성자에게만 내려감, 그 외 null
    private Integer likes;
    private List<String> tags;       // skills
    private List<String> positions;
    private String author;           // 작성자 닉네임
    private String authorUsername;   // 작성자 username (이메일)
    private int participants;        // 팀장 + 수락된 멤버 수
    private Integer seasonYear;
    private SeasonType seasonType;
    private CoverColor coverColor;
    private String resultUrl;
    private LocalDateTime completedAt; // null이면 진행 중
    private List<String> questions;    // project_question이 비어 있으면 [question]
    private LocalDateTime closedAt;    // 팀장이 모집을 마감한 시각 (null이면 마감 안 함)
    private Boolean isLeader;          // 로그인한 사람이 이 프로젝트의 팀장(생성자)인지 (비로그인이면 false)
    // 아래는 상세 조회에서만 채워진다 (목록에서는 null)
    private List<ResponseProjectMember> members;          // 팀장 + 수락된 멤버
    private ProjectApplicationStatus myApplicationStatus; // 로그인한 사람의 지원 상태 (지원 안 했거나 팀장이면 null)
    private Integer acceptedMemberCount;                  // 수락된 팀원 수 (팀장 제외, 탈퇴 회원 제외)
    private Integer pendingApplicationCount;              // 대기 중인 신청자 수 — 팀장에게만, 그 외 null
}
