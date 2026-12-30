package com.cdy.cdy.domain.apply;

import com.cdy.cdy.domain.apply.dto.RequestApply;
import com.cdy.cdy.domain.apply.entity.Application;
import com.cdy.cdy.domain.apply.repository.ApplicationRepository;
import com.cdy.cdy.domain.apply.service.ApplicationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

import java.util.Optional;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/**
 * 크루 신청 + 디스코드 알림 통합 테스트 공통 설정.
 * H2(test 프로필)에 실제로 저장하고, 서비스 트랜잭션이 커밋된 뒤 알림이 나가는 흐름 그대로 검증한다.
 * (테스트 메서드에 @Transactional 을 붙이지 않는다 — 붙이면 커밋이 안 돼 알림 리스너가 돌지 않는다)
 */
@SpringBootTest(properties = {
        "jwt.secret=test-secret-key-for-crew-apply-notify-0123456789",
        "jwt.accessTokenExpiresIn=3600000",
        "jwt.refreshTokenExpiresIn=604800000",
        "storage.bucket=test",
        "storage.accessKey=test",
        "storage.secretKey=test",
        "storage.endpoint=http://localhost:9",
        "storage.region=auto",
        "storage.presignSecond=300",
        "discord.apply.retry-backoff-ms=20",
})
@ActiveProfiles("test")
abstract class CrewApplyTestSupport {

    static final String PHONE = "010-1234-5678";
    static final String EMAIL = "crew-apply-test@example.com";

    // test 프로필에서는 R2Config(@Profile("!test"))가 빠지므로 이미지 저장소 빈은 목으로 채운다
    @MockitoBean
    S3Client s3Client;

    @MockitoBean
    S3Presigner s3Presigner;

    @Autowired
    ApplicationService applicationService;

    @Autowired
    ApplicationRepository applicationRepository;

    /** 신청을 넣고, 같은 닉네임으로 저장된 신청을 찾아 돌려준다 */
    Application applyAndFind(String nickname, String field) {
        RequestApply dto = new RequestApply();
        ReflectionTestUtils.setField(dto, "name", "홍길동");
        ReflectionTestUtils.setField(dto, "nickname", nickname);
        ReflectionTestUtils.setField(dto, "phone", PHONE);
        ReflectionTestUtils.setField(dto, "email", EMAIL);
        ReflectionTestUtils.setField(dto, "field", field);
        applicationService.apply(dto);
        return findByNickname(nickname).orElseThrow(() -> new AssertionError("신청이 저장되지 않았다: " + nickname));
    }

    Optional<Application> findByNickname(String nickname) {
        return applicationRepository.findAll().stream().filter((a) -> nickname.equals(a.getNickname())).findFirst();
    }

    static String uniqueNickname() {
        return "테스터-" + UUID.randomUUID().toString().substring(0, 8);
    }

    static boolean waitUntil(BooleanSupplier condition, long timeoutMs) throws InterruptedException {
        long end = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < end) {
            if (condition.getAsBoolean()) return true;
            Thread.sleep(25);
        }
        return condition.getAsBoolean();
    }
}
