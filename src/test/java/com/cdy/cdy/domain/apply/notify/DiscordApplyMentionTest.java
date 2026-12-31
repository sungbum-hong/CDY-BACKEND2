package com.cdy.cdy.domain.apply.notify;

import com.cdy.cdy.domain.apply.event.CrewApplicationSubmittedEvent;
import com.cdy.cdy.domain.users.entity.UserCategory;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 운영자 멘션(환경변수 DISCORD_APPLY_MENTION_USER_ID): 있음 / 없음 / 숫자 아님 / 신청자 이름에 @everyone.
 * 스프링 없이 알리미를 직접 만들어, 테스트 안에서 띄운 HTTP 서버로 실제 보내지는 JSON을 확인한다.
 */
@DisplayName("크루 신청 디스코드 알림 - 운영자 멘션")
class DiscordApplyMentionTest {

    static final String OPERATOR_ID = "123456789012345678";
    static final HttpServer server;
    static final List<String> bodies = new CopyOnWriteArrayList<>();

    static {
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        server.createContext("/api/webhooks/test/token", (exchange) -> {
            bodies.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
        });
        server.start();
    }

    @AfterAll
    static void stopServer() {
        server.stop(0);
    }

    @BeforeEach
    void reset() {
        bodies.clear();
    }

    /** 주어진 멘션 설정으로 알림 1건을 보내고, 서버가 받은 본문을 돌려준다 */
    static String sendWith(String mentionUserId, String nickname) {
        DiscordApplyNotifier notifier = new DiscordApplyNotifier(
                "http://127.0.0.1:" + server.getAddress().getPort() + "/api/webhooks/test/token",
                mentionUserId, 500, 20);
        try {
            notifier.send(new CrewApplicationSubmittedEvent(1L, nickname, "홍길동", UserCategory.CODING, LocalDateTime.now()));
        } finally {
            notifier.destroy();
        }
        assertThat(bodies).hasSize(1);
        return bodies.get(0);
    }

    @Test
    @DisplayName("멘션 있음: content 맨 앞에 <@운영자ID> + 제목, 운영자만 멘션 허용")
    void mentionsOperatorInContent() {
        String body = sendWith(OPERATOR_ID, "테스터");

        assertThat(body)
                .startsWith("{\"content\":\"<@" + OPERATOR_ID + "> 새 크루 신청이 왔어요\",")
                .contains("\"allowed_mentions\":{\"parse\":[],\"users\":[\"" + OPERATOR_ID + "\"]}")
                .contains("\"embeds\":[")
                .doesNotContain("\"flags\""); // 조용한 메시지(4096)면 휴대폰 푸시가 안 온다
    }

    @Test
    @DisplayName("멘션 있음 + 이름에 @everyone·@here·<@다른ID>: 운영자 말고는 아무도 멘션되지 않음")
    void onlyOperatorMentionedEvenIfNicknameHasMentions() {
        String body = sendWith(OPERATOR_ID, "@everyone @here <@999999999999999999>");

        // content 는 운영자 멘션 + 고정 문구뿐 (신청자가 쓴 글자는 embed 에만 들어간다)
        assertThat(body).startsWith("{\"content\":\"<@" + OPERATOR_ID + "> 새 크루 신청이 왔어요\",");
        // parse 가 비어 있어 @everyone/@here 는 무시되고, users 에는 운영자 한 명뿐
        assertThat(body).contains("\"allowed_mentions\":{\"parse\":[],\"users\":[\"" + OPERATOR_ID + "\"]}");
        // 이름 속 <@id> 는 이스케이프돼 멘션 문법이 아님 (JSON 안이라 \ 가 두 번)
        assertThat(body).contains("@everyone @here \\\\<@999999999999999999\\\\>");
    }

    @ParameterizedTest(name = "[{index}] {0}")
    @ValueSource(strings = {"", "   "})
    @DisplayName("멘션 없음: 지금처럼 content 없이, 아무도 멘션하지 않음")
    void noMentionWhenMissing(String mentionUserId) {
        String body = sendWith(mentionUserId, "테스터");

        assertThat(body)
                .startsWith("{\"embeds\":[")
                .doesNotContain("\"content\"")
                .contains("\"allowed_mentions\":{\"parse\":[]}")
                .doesNotContain("\"flags\"");
    }

    @Test
    @DisplayName("멘션 설정이 null(환경변수 자체가 없음): 멘션 없이 보냄")
    void noMentionWhenNull() {
        String body = sendWith(null, "테스터");

        assertThat(body).doesNotContain("\"content\"").contains("\"allowed_mentions\":{\"parse\":[]}");
    }

    @ParameterizedTest(name = "[{index}] {0}")
    @ValueSource(strings = {"abc", "<@123456789012345678>", "1234abcd", "-123", "12 34", "１２３"})
    @DisplayName("멘션 값이 숫자가 아님: 멘션 없이 보냄")
    void noMentionWhenNotNumeric(String mentionUserId) {
        String body = sendWith(mentionUserId, "테스터");

        assertThat(body)
                .doesNotContain("\"content\"")
                .doesNotContain("\"users\"")
                .contains("\"allowed_mentions\":{\"parse\":[]}");
    }

    @Test
    @DisplayName("멘션 값 앞뒤 공백은 무시")
    void trimsMentionUserId() {
        String body = sendWith("  " + OPERATOR_ID + "\n", "테스터");

        assertThat(body).startsWith("{\"content\":\"<@" + OPERATOR_ID + "> 새 크루 신청이 왔어요\",");
    }
}
