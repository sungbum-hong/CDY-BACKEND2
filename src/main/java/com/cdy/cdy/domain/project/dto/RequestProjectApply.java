package com.cdy.cdy.domain.project.dto;

import lombok.Getter;
import lombok.NoArgsConstructor;

import java.util.List;

@Getter
@NoArgsConstructor
public class RequestProjectApply {
    private String position;       // 프로젝트에 포지션이 있으면 그중 하나 (필수)
    private List<String> answers;  // 지원 질문 순서대로
    private String message;        // 지원 메시지 (선택)
}
