package com.cdy.cdy.domain.apply.event;

import com.cdy.cdy.domain.users.entity.UserCategory;

import java.time.LocalDateTime;

/**
 * 크루 신청이 저장됐을 때 발행하는 이벤트 (운영자 알림용).
 * 연락처·이메일은 알림에 쓰지 않으므로 아예 담지 않는다.
 */
public record CrewApplicationSubmittedEvent(
        Long applicationId,
        String nickname,
        String name,
        UserCategory field,
        LocalDateTime createdAt
) {
}
