package com.cdy.cdy.domain.apply.notify;

import com.cdy.cdy.domain.apply.event.CrewApplicationSubmittedEvent;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.net.URI;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 크루 신청이 DB에 커밋된 뒤 운영자 디스코드 채널로 알림을 보낸다.
 *
 * - 웹후크 주소는 환경변수 DISCORD_APPLY_WEBHOOK_URL 에서만 읽고, 로그에도 남기지 않는다 (주소 자체가 비밀번호 역할).
 * - 환경변수가 없으면 알림만 건너뛴다. 서버는 정상 실행.
 * - 별도 스레드에서 보낸다. 타임아웃 5초, 실패하면 최대 3번 재시도. 실패해도 신청 처리에는 영향이 없다.
 * - 연락처·이메일은 이벤트에 아예 없다. 사용자가 쓴 닉네임은 멘션(allowed_mentions)·마크다운이 먹지 않게 보낸다.
 * - 환경변수 DISCORD_APPLY_MENTION_USER_ID(디스코드 사용자 ID, 숫자)가 있으면 content 에서 그 운영자만 멘션해 휴대폰 푸시가 가게 한다.
 *   embed 안의 멘션은 알림이 안 가서 content 에 넣는다. 값이 없거나 숫자가 아니면 멘션 없이 보낸다.
 */
@Slf4j
@Component
public class DiscordApplyNotifier implements DisposableBean {

    static final String TITLE = "새 크루 신청이 왔어요";
    static final String ADMIN_URL = "https://www.codiyoung.com/admin";
    static final int MAX_RETRIES = 3;

    private static final int COLOR = 0x5B3DF5;
    private static final long MAX_RETRY_AFTER_MS = 10_000;
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy.MM.dd (E) HH:mm", Locale.KOREAN);

    private final URI webhookUri;
    private final String mentionUserId;
    private final long retryBackoffMs;
    private final RestClient restClient;
    private final ThreadPoolTaskExecutor executor;

    public DiscordApplyNotifier(
            @Value("${DISCORD_APPLY_WEBHOOK_URL:}") String webhookUrl,
            @Value("${DISCORD_APPLY_MENTION_USER_ID:}") String mentionUserId,
            @Value("${discord.apply.timeout-ms:5000}") long timeoutMs,
            @Value("${discord.apply.retry-backoff-ms:1000}") long retryBackoffMs) {
        this.webhookUri = parseWebhook(webhookUrl);
        this.mentionUserId = parseMentionUserId(mentionUserId);
        this.retryBackoffMs = retryBackoffMs;

        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofMillis(timeoutMs));
        factory.setReadTimeout(Duration.ofMillis(timeoutMs));
        this.restClient = RestClient.builder().requestFactory(factory).build();

        // 스프링 기본 TaskExecutor 빈을 대체하지 않도록 빈으로 등록하지 않고 여기서만 쓴다
        this.executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(2);
        executor.setQueueCapacity(100);
        executor.setThreadNamePrefix("discord-apply-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(10);
        executor.initialize();
    }

    private static URI parseWebhook(String raw) {
        String url = raw == null ? "" : raw.trim();
        if (url.isEmpty()) {
            log.info("[DiscordApply] DISCORD_APPLY_WEBHOOK_URL 없음 → 크루 신청 알림을 보내지 않습니다");
            return null;
        }
        try {
            URI uri = URI.create(url);
            if (("https".equals(uri.getScheme()) || "http".equals(uri.getScheme())) && uri.getHost() != null) {
                return uri;
            }
        } catch (IllegalArgumentException ignored) {
            // 아래에서 경고만 남긴다 (주소는 로그에 남기지 않음)
        }
        log.warn("[DiscordApply] DISCORD_APPLY_WEBHOOK_URL 형식이 올바르지 않아 크루 신청 알림을 보내지 않습니다");
        return null;
    }

    private static String parseMentionUserId(String raw) {
        String id = raw == null ? "" : raw.trim();
        if (id.isEmpty()) return null;
        if (id.matches("[0-9]+")) return id;
        // 다른 값(웹후크 주소 등)을 잘못 넣었을 수도 있어 값은 로그에 남기지 않는다
        log.warn("[DiscordApply] DISCORD_APPLY_MENTION_USER_ID 가 숫자가 아니라 멘션 없이 보냅니다");
        return null;
    }

    /** 신청 트랜잭션이 커밋된 뒤에만 호출된다. 전송은 별도 스레드로 넘기고 바로 돌아온다. */
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onApplicationSubmitted(CrewApplicationSubmittedEvent event) {
        if (webhookUri == null) return;
        try {
            executor.execute(() -> send(event));
        } catch (RuntimeException e) {
            log.warn("[DiscordApply] 알림 대기열이 가득 차 건너뜀 - applicationId: {}", event.applicationId());
        }
    }

    void send(CrewApplicationSubmittedEvent event) {
        Map<String, Object> payload = buildPayload(event);
        String reason = "";
        int attempt = 0;
        while (attempt <= MAX_RETRIES) {
            attempt++;
            long waitMs = retryBackoffMs * attempt;
            try {
                restClient.post()
                        .uri(webhookUri)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(payload)
                        .retrieve()
                        .toBodilessEntity();
                log.info("[DiscordApply] 알림 전송 - applicationId: {}, 시도: {}회", event.applicationId(), attempt);
                return;
            } catch (RestClientResponseException e) {
                int status = e.getStatusCode().value();
                reason = "HTTP " + status;
                // 429(너무 많은 요청)·5xx만 다시 시도. 404(웹후크 삭제)·400 같은 4xx는 다시 보내도 같다
                if (status != 429 && status < 500) break;
                if (status == 429) waitMs = retryAfterMs(e, waitMs);
            } catch (RuntimeException e) {
                // 예외 메시지에 웹후크 주소가 들어갈 수 있어 예외 종류만 남긴다
                reason = rootCause(e).getClass().getSimpleName();
            }
            if (attempt <= MAX_RETRIES && !sleep(waitMs)) break;
        }
        log.warn("[DiscordApply] 알림 전송 실패 - applicationId: {}, 시도: {}회, 원인: {}", event.applicationId(), attempt, reason);
    }

    Map<String, Object> buildPayload(CrewApplicationSubmittedEvent event) {
        boolean hasNickname = event.nickname() != null && !event.nickname().isBlank();
        String who = discordText(hasNickname ? event.nickname() : event.name(), 50);
        String field = event.field() != null ? event.field().getDescription() : "-";
        LocalDateTime createdAt = event.createdAt() != null ? event.createdAt() : LocalDateTime.now();
        ZonedDateTime kst = createdAt.atZone(ZoneId.systemDefault()).withZoneSameInstant(KST);

        Map<String, Object> embed = new LinkedHashMap<>();
        embed.put("title", TITLE);
        embed.put("url", ADMIN_URL);
        embed.put("color", COLOR);
        embed.put("fields", List.of(
                field(hasNickname ? "닉네임" : "이름", who.isEmpty() ? "-" : who, true),
                field("지원 분야", field, true),
                field("신청 번호", "#" + event.applicationId(), true),
                field("신청 시간", kst.format(TIME_FORMAT) + " (한국 시간)", false),
                field("자세한 내용", "연락처 등 자세한 내용은 [관리자 페이지 › 신청 관리](" + ADMIN_URL + ")에서 확인해 주세요.", false)
        ));
        embed.put("timestamp", kst.toOffsetDateTime().toString());

        Map<String, Object> payload = new LinkedHashMap<>();
        // 이름에 @everyone, @here, <@id> 가 있어도 아무도 멘션되지 않게 (멘션 설정이 있으면 그 운영자만)
        Map<String, Object> allowedMentions = new LinkedHashMap<>();
        allowedMentions.put("parse", List.of());
        if (mentionUserId != null) {
            payload.put("content", "<@" + mentionUserId + "> " + TITLE);
            allowedMentions.put("users", List.of(mentionUserId));
        }
        payload.put("embeds", List.of(embed));
        payload.put("allowed_mentions", allowedMentions);
        return payload;
    }

    private static Map<String, Object> field(String name, String value, boolean inline) {
        return Map.of("name", name, "value", value, "inline", inline);
    }

    /** 줄바꿈·제어문자 제거, 길이 제한, 디스코드 마크다운(굵게·링크 등)이 먹지 않게 이스케이프 */
    static String discordText(String raw, int max) {
        if (raw == null) return "";
        String text = raw.replaceAll("[\\p{Cntrl}\\s]+", " ").trim();
        if (text.codePointCount(0, text.length()) > max) {
            text = text.substring(0, text.offsetByCodePoints(0, max - 1)) + "…";
        }
        return text.replaceAll("([\\\\*_~`|>#\\[\\]()<-])", "\\\\$1");
    }

    private static long retryAfterMs(RestClientResponseException e, long fallbackMs) {
        String header = e.getResponseHeaders() != null ? e.getResponseHeaders().getFirst("Retry-After") : null;
        try {
            return header == null ? fallbackMs : Math.min((long) (Double.parseDouble(header) * 1000), MAX_RETRY_AFTER_MS);
        } catch (NumberFormatException ignored) {
            return fallbackMs;
        }
    }

    private static Throwable rootCause(Throwable e) {
        Throwable cur = e;
        while (cur.getCause() != null && cur.getCause() != cur) cur = cur.getCause();
        return cur;
    }

    private static boolean sleep(long ms) {
        try {
            Thread.sleep(ms);
            return true;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    @Override
    public void destroy() {
        executor.shutdown();
    }
}
