package com.cdy.cdy.domain.project.dto;

import com.cdy.cdy.domain.project.entity.CoverColor;
import com.cdy.cdy.domain.project.entity.SeasonType;
import lombok.Builder;
import lombok.Getter;

import java.time.LocalDateTime;
import java.util.List;

@Getter
@Builder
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
    private int participants;
    private Integer seasonYear;
    private SeasonType seasonType;
    private CoverColor coverColor;
    private String resultUrl;
    private LocalDateTime completedAt; // null이면 진행 중
    private List<String> questions;    // project_question이 비어 있으면 [question]
}
