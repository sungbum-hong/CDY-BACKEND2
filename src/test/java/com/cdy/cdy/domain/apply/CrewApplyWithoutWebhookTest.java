package com.cdy.cdy.domain.apply;

import com.cdy.cdy.domain.apply.entity.Application;
import com.cdy.cdy.domain.apply.notify.DiscordApplyNotifier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 환경변수 DISCORD_APPLY_WEBHOOK_URL 이 없을 때: 서버가 정상으로 뜨고, 신청도 정상 저장, 알림만 건너뜀.
 * (개발 PC에 실제 값이 있어도 여기서는 빈 값으로 덮어쓴다)
 */
@DisplayName("크루 신청 디스코드 알림 - 웹후크 없음")
@TestPropertySource(properties = "DISCORD_APPLY_WEBHOOK_URL=")
class CrewApplyWithoutWebhookTest extends CrewApplyTestSupport {

    @Autowired
    DiscordApplyNotifier notifier;

    @Test
    @DisplayName("환경변수 없음: 신청은 정상 저장, 알림은 보내지 않음")
    void applicationSavedWithoutWebhook() {
        assertThat(ReflectionTestUtils.getField(notifier, "webhookUri")).isNull();

        String nickname = uniqueNickname();
        Application saved = applyAndFind(nickname, "CODING");

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getPhone()).isEqualTo(PHONE);
        assertThat(saved.getEmail()).isEqualTo(EMAIL);
    }
}
