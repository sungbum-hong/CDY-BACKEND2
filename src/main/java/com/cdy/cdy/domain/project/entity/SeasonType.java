package com.cdy.cdy.domain.project.entity;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum SeasonType {
    FIRST_HALF("상반기"),
    SECOND_HALF("하반기"),
    FREE("자유 프로젝트");

    private final String description;
}
