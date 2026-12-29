package com.cdy.cdy.domain.project.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor
public class RequestCompleteProject {
    private String resultUrl;   // 선택. http(s)://로 시작, 500자 이하
}
