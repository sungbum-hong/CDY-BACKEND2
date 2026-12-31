package com.cdy.cdy.domain.apply;

import com.cdy.cdy.domain.apply.entity.Application;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 웹후크 주소가 있을 때: 정상 전송 / 전송 실패(재시도) / 타임아웃 / 4xx / 저장 실패 시 알림 없음.
 * 디스코드 대신 테스트 안에서 띄운 HTTP 서버로 보낸다 (실제 디스코드로는 절대 안 나감).
 */
@DisplayName("크루 신청 디스코드 알림 - 웹후크 있음")
class CrewApplyDiscordNotifyTest extends CrewApplyTestSupport {

    static final HttpServer server;
    static final List<String> bodies = new CopyOnWriteArrayList<>();
    static volatile int responseStatus = 204;
    static volatile long responseDelayMs = 0;

    static {
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        server.createContext("/api/webhooks/test/token", (exchange) -> {
            bodies.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            try {
                if (responseDelayMs > 0) Thread.sleep(responseDelayMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            exchange.sendResponseHeaders(responseStatus, -1);
            exchange.close();
        });
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();
    }

    @DynamicPropertySource
    static void webhook(DynamicPropertyRegistry registry) {
        registry.add("DISCORD_APPLY_WEBHOOK_URL",
                () -> "http://127.0.0.1:" + server.getAddress().getPort() + "/api/webhooks/test/token");
        registry.add("discord.apply.timeout-ms", () -> "500");
        // 운영자 멘션은 DiscordApplyMentionTest 에서 본다. 개발 PC에 값이 있어도 여기서는 멘션 없이
        registry.add("DISCORD_APPLY_MENTION_USER_ID", () -> "");
    }

    @AfterAll
    static void stopServer() {
        server.stop(0);
    }

    @BeforeEach
    void reset() {
        bodies.clear();
        responseStatus = 204;
        responseDelayMs = 0;
    }

    @Test
    @DisplayName("정상 전송: 신청 저장 → 알림 1번, 개인정보 없음, 멘션 막힘")
    void sendsNotificationAfterSave() throws Exception {
        String nickname = uniqueNickname() + " @everyone **굵게**";
        Application saved = applyAndFind(nickname, "CODING");

        assertThat(waitUntil(() -> bodies.size() == 1, 5000)).isTrue();
        String body = bodies.get(0);
        assertThat(body)
                .contains("새 크루 신청이 왔어요")
                .contains("\"name\":\"닉네임\"")
                .contains("@everyone \\\\*\\\\*굵게\\\\*\\\\*") // 마크다운 이스케이프 (JSON 안이라 \ 가 두 번)
                .contains("코딩")
                .contains("#" + saved.getId())
                .contains("(한국 시간)")
                .contains("https://www.codiyoung.com/admin")
                .contains("\"allowed_mentions\":{\"parse\":[]}")
                .doesNotContain("\"content\"")
                .doesNotContain("\"flags\"")
                .doesNotContain(PHONE)
                .doesNotContain(EMAIL)
                .doesNotContain("홍길동"); // 닉네임이 있으면 실명은 안 보낸다
        Thread.sleep(200);
        assertThat(bodies).hasSize(1);
    }

    @Test
    @DisplayName("전송 실패(500): 신청은 정상 완료, 알림은 최대 3번 재시도(총 4번)")
    void applicationSavedEvenIfWebhookFails() throws Exception {
        responseStatus = 500;
        String nickname = uniqueNickname();
        Application saved = applyAndFind(nickname, "DESIGN");

        assertThat(saved.getId()).isNotNull();
        assertThat(waitUntil(() -> bodies.size() == 4, 5000)).isTrue();
        Thread.sleep(300);
        assertThat(bodies).hasSize(4);
        assertThat(findByNickname(nickname)).isPresent();
    }

    @Test
    @DisplayName("응답 없음(타임아웃): 신청은 바로 완료, 알림은 시간 초과 후 재시도")
    void applicationSavedEvenIfWebhookTimesOut() throws Exception {
        responseDelayMs = 1500; // 테스트 타임아웃 500ms보다 길게
        String nickname = uniqueNickname();

        long start = System.currentTimeMillis();
        Application saved = applyAndFind(nickname, "EDITING");
        long elapsed = System.currentTimeMillis() - start;

        assertThat(saved.getId()).isNotNull();
        assertThat(elapsed).as("신청 응답이 알림을 기다리지 않음").isLessThan(1000);
        assertThat(waitUntil(() -> bodies.size() == 4, 8000)).isTrue();
    }

    @Test
    @DisplayName("404(웹후크 삭제 등 4xx): 다시 보내도 같으니 재시도하지 않음, 신청은 정상")
    void noRetryOnClientError() throws Exception {
        responseStatus = 404;
        String nickname = uniqueNickname();
        applyAndFind(nickname, "CODING");

        assertThat(waitUntil(() -> bodies.size() == 1, 5000)).isTrue();
        Thread.sleep(300);
        assertThat(bodies).hasSize(1);
    }

    @Test
    @DisplayName("신청 저장이 실패하면(잘못된 분야) 알림도 안 나감")
    void noNotificationWhenApplyFails() throws Exception {
        String nickname = uniqueNickname();
        assertThatThrownBy(() -> applyAndFind(nickname, "WRONG")).isInstanceOf(IllegalArgumentException.class);

        Thread.sleep(300);
        assertThat(bodies).isEmpty();
        assertThat(findByNickname(nickname)).isEmpty();
    }
}
