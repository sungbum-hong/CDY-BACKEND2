package com.cdy.cdy.domain.project.dto;

import com.cdy.cdy.domain.project.entity.CoverColor;
import com.cdy.cdy.domain.project.entity.SeasonType;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.List;

@Getter
@NoArgsConstructor
public class RequestProject {
    private String title;
    private String slogan;
    private String description;
    private String imageUrl;
    private Integer maxParticipants;
    private String deadline;
    private String question;
    private String openTalkUrl;
    private List<String> skills;
    private List<String> positions;
    private Integer seasonYear;
    private SeasonType seasonType;
    private CoverColor coverColor;
    private List<String> questions;  // 최대 3개. null이면 기존 질문 유지(수정 시)
}
