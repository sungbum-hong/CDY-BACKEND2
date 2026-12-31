# CDY API 명세

Base URL: `https://cdy-backend2-production.up.railway.app`
인증: `Authorization: Bearer {accessToken}`
CORS 허용: origin `https://www.codiyoung.com` · `https://codiyoung.com` · `http://localhost:5173`, 메서드 `GET POST PUT PATCH DELETE OPTIONS`

에러 응답 공통 형태:

```json
{ "status": 400, "messages": "에러 메시지", "timestamp": "2026-12-29T21:00:00" }
```

| 상태 | 의미 |
|---|---|
| 400 | 잘못된 요청 (검증 실패, 작성자 아님 등) |
| 401 | 로그인 필요 |
| 403 | 권한 부족 (어드민 API, 팀장이 아닌 사람의 프로젝트 삭제) |
| 404 | 없는 리소스 / 삭제된 리소스 |
| 409 | 현재 상태로는 처리할 수 없음 (완료한 프로젝트 삭제) |

> 현재 이 문서는 **프로젝트 API**만 다룬다. 다른 도메인은 추후 추가.

---

## 프로젝트

### 공통 타입

**SeasonType** — 모집 시즌 구분

| 값 | 의미 |
|---|---|
| `FIRST_HALF` | 상반기 |
| `SECOND_HALF` | 하반기 |
| `FREE` | 자유 프로젝트 |

**CoverColor** — 대표 이미지(`image`)가 없을 때 프론트가 쓰는 기본 커버 색

`PURPLE` · `PINK` · `YELLOW` · `MINT` · `SKY` · `BLACK`

enum 값은 대문자 그대로 보내야 하며, 목록에 없는 값이면 **400**.

### ResponseProject

목록 / 상세 / 완료 API가 모두 이 형태를 쓴다.

| 필드 | 타입 | 설명 |
|---|---|---|
| `id` | number | |
| `title` | string | |
| `slogan` | string \| null | |
| `description` | string \| null | |
| `image` | string \| null | 대표 이미지 URL |
| `maxParticipants` | number \| null | |
| `deadline` | string \| null | 모집 마감일 (`YYYY-MM-DD`) |
| `question` | string \| null | **(기존 필드, 유지)** 단일 질문. `questions`를 쓰면 첫 번째 질문과 같은 값 |
| `openTalkUrl` | string \| null | **프로젝트 생성자와 수락된 팀원에게만** 값이 내려가고 그 외는 `null` (프론트 화면에는 노출하지 않음) |
| `likes` | number | |
| `tags` | string[] | 기술 스택 (요청의 `skills`) |
| `positions` | string[] | 모집 포지션 |
| `author` | string | 작성자 닉네임 |
| `authorUsername` | string | 작성자 username(이메일) |
| `participants` | number | 팀장 + 수락된 팀원 수 (탈퇴 회원 제외) |
| `seasonYear` | number \| null | 🆕 예: `2027` |
| `seasonType` | SeasonType \| null | 🆕 |
| `coverColor` | CoverColor \| null | 🆕 |
| `resultUrl` | string \| null | 🆕 완료 시 등록한 결과물 링크 |
| `completedAt` | string \| null | 🆕 완료 처리 시각(ISO-8601). `null`이면 진행 중 |
| `questions` | string[] | 🆕 지원 질문(최대 3개, 순서대로). 새 질문 데이터가 없으면 기존 `question`을 `[question]`으로, 그것도 없으면 `[]` |
| `closedAt` | string \| null | 🆕 팀장이 모집을 마감한 시각. `null`이면 마감일 전까지 모집 중 |
| `isLeader` | boolean | 🆕 로그인한 사람이 이 프로젝트의 팀장(생성자)인지. 비로그인이면 `false` (목록·`/my`·상세 모두) |
| `members` | ProjectMember[] \| null | 🆕 **상세 조회에서만**. 팀장 + 수락된 팀원 (팀장 먼저, 이후 수락 순) |
| `myApplicationStatus` | `PENDING` \| `ACCEPTED` \| `REJECTED` \| null | 🆕 **상세 조회에서만**. 로그인한 사람의 지원 상태 (안 했거나 팀장·비로그인이면 null) |
| `acceptedMemberCount` | number \| null | 🆕 **상세 조회에서만**. 수락된 팀원 수 (팀장 제외, 탈퇴 회원 제외) |
| `pendingApplicationCount` | number \| null | 🆕 **상세 조회에서만, 팀장에게만**. 답변을 기다리는 신청자 수 (탈퇴 회원 제외). 그 외 `null` |

**ProjectMember**: `userId`, `nickname`, `avatar`(URL 또는 null), `field`(코딩/디자인/영상편집), `role`(`LEADER` 또는 `MEMBER`), `position`(멤버가 지원한 포지션, 팀장은 null)

**상태 판정** (프론트 `utils/project.js`): `completedAt` 있음 → 완료 / 마감일 지남 → 진행 중 / `closedAt` 있음 → 모집 마감 / 그 외 → 모집 중

```json
{
  "id": 3,
  "title": "코디영 스터디 매칭 앱",
  "slogan": "함께 공부할 사람을 찾아요",
  "description": "<p>...</p>",
  "image": null,
  "maxParticipants": 4,
  "deadline": "2027-02-28",
  "question": "지원 동기를 알려주세요",
  "openTalkUrl": null,
  "likes": 0,
  "tags": ["React", "Node.js"],
  "positions": ["프론트엔드", "백엔드"],
  "author": "DDOLECK",
  "authorUsername": "user@example.com",
  "participants": 1,
  "seasonYear": 2027,
  "seasonType": "FIRST_HALF",
  "coverColor": "MINT",
  "resultUrl": null,
  "completedAt": null,
  "questions": ["지원 동기를 알려주세요", "사용해 본 기술은?", "주당 가능 시간은?"]
}
```

---

### GET `/api/v1/projects` — 목록 조회

- 인증: 선택 (비로그인 가능). 토큰을 보내면 본인이 만들었거나 팀원으로 수락된 프로젝트에만 `openTalkUrl`이 채워진다.
- 정렬: 최신 생성순. 삭제된 프로젝트 제외.
- 응답: `ResponseProject[]`
- 쿼리 파라미터 🆕 (모두 선택, 없으면 위와 같이 전체 최신순)

| 파라미터 | 값 | 설명 |
|---|---|---|
| `status` | `RECRUITING` | 모집 중만: 완료·모집 마감 전이고 마감일(오늘 포함)이 안 지났으며 인원이 남은 프로젝트 |
| `sort` | `latest`(기본) \| `deadline` | `deadline`: 마감일 가까운 순, 마감일 없는 프로젝트는 뒤 (같으면 최신순) |
| `size` | 1~100 | 최대 개수 |

예) 홈 "팀원을 찾고 있는 프로젝트": `GET /api/v1/projects?status=RECRUITING&sort=deadline&size=4`
잘못된 값은 400.

### GET `/api/v1/projects/my` — 마이페이지 프로젝트 목록 🆕

- 인증: **필수** (비로그인 401)
- 각 목록은 `ResponseProject[]` (최신 생성순). 본인 프로젝트이므로 `openTalkUrl`이 채워진다.

| 필드 | 설명 |
|---|---|
| `counts.all` | 아래 목록 합집합의 프로젝트 수 (같은 프로젝트가 여러 목록에 있어도 1개) |
| `counts.ongoing` / `ongoing` | 내가 만들었거나 팀원으로 수락된 프로젝트 중 미완료 |
| `counts.completed` / `completed` | 내가 만들었거나 팀원으로 수락된 프로젝트 중 완료 |
| `counts.applied` / `applied` | 내가 지원해서 **대기 중(PENDING)** 인 프로젝트 (거절된 지원은 제외) |
| `counts.liked` / `liked` | 관심(좋아요) 프로젝트 — ⚠️ 좋아요 데이터가 아직 없어 **항상 0 / []** |

```json
{
  "counts": { "all": 2, "ongoing": 1, "applied": 0, "completed": 1, "liked": 0 },
  "ongoing":   [ { "id": 5, "title": "...", "completedAt": null } ],
  "applied":   [],
  "completed": [ { "id": 3, "title": "...", "completedAt": "2026-12-29T21:00:00", "resultUrl": "https://..." } ],
  "liked":     []
}
```

### GET `/api/v1/projects/{projectId}` — 상세 조회

- 인증: 선택. `openTalkUrl`은 생성자·수락된 팀원에게만.
- 응답: `ResponseProject` + `members`, `myApplicationStatus`
- 404: 없거나 삭제된 프로젝트

### POST `/api/v1/projects` — 생성

- 인증: 필수
- 응답: `200 "프로젝트가 생성되었습니다."`

| 필드 | 타입 | 설명 |
|---|---|---|
| `title` | string | 필수 |
| `slogan`, `description`, `imageUrl`, `deadline`, `openTalkUrl` | string | |
| `maxParticipants` | number | |
| `skills`, `positions` | string[] | |
| `question` | string | (기존) 단일 질문. `questions`를 보내면 무시되고 `questions[0]`이 저장됨 |
| `seasonYear` | number | 🆕 |
| `seasonType` | SeasonType | 🆕 |
| `coverColor` | CoverColor | 🆕 |
| `questions` | string[] | 🆕 최대 3개. 빈 문자열은 버리고 앞뒤 공백 제거. 4개 이상이면 **400** |

```json
{
  "title": "코디영 스터디 매칭 앱",
  "slogan": "함께 공부할 사람을 찾아요",
  "maxParticipants": 4,
  "deadline": "2027-02-28",
  "openTalkUrl": "https://open.kakao.com/o/xxxx",
  "skills": ["React"],
  "positions": ["프론트엔드"],
  "seasonYear": 2027,
  "seasonType": "FIRST_HALF",
  "coverColor": "MINT",
  "questions": ["지원 동기를 알려주세요", "사용해 본 기술은?"]
}
```

### PUT `/api/v1/projects/{projectId}` — 수정

- 인증: 필수, **작성자만** (아니면 400)
- 요청: 생성과 같은 필드
- 응답: `200 "프로젝트가 수정되었습니다."`
- 기존 필드는 이전과 동일하게 보낸 값으로 덮어쓴다. 단,
  - `imageUrl`: 보내지 않거나 null이면 유지, **빈 문자열이면 대표 이미지 삭제**
  - `openTalkUrl`: 보내지 않거나 null이면 유지 (프로젝트 폼에서 입력칸이 빠졌기 때문 — 기존 값 보존)
  - `maxParticipants`: null이면 유지
- 🆕 필드 규칙 (기존 클라이언트가 보내지 않아도 값이 지워지지 않도록):
  - `seasonYear` / `seasonType` / `coverColor`: **보내지 않거나 null이면 기존 값 유지**
  - `questions`: **보내지 않으면(null) 기존 질문 유지**, 배열을 보내면 통째로 교체 (`[]`이면 전부 삭제)
- 404: 없거나 삭제된 프로젝트

### PATCH `/api/v1/projects/{projectId}/complete` — 완료 처리 🆕

- 인증: 필수, **작성자만** (아니면 400)
- 요청 (본문 생략 가능):

| 필드 | 타입 | 설명 |
|---|---|---|
| `resultUrl` | string \| null | 결과물 링크. 선택. `http://` 또는 `https://`로 시작, 500자 이하 (아니면 400) |

```json
{ "resultUrl": "https://github.com/cdy/project-result" }
```

- 응답: 완료된 `ResponseProject` (`completedAt`, `resultUrl` 채워짐)
- 이미 완료된 프로젝트에 다시 호출하면 `resultUrl`만 바뀌고 `completedAt`(최초 완료 시각)은 유지된다.
- 404: 없거나 삭제된 프로젝트

### PATCH `/api/v1/projects/{projectId}/close` — 모집 마감 🆕

- 인증: 필수, **팀장만** (아니면 400)
- 응답: 상세 형태의 `ResponseProject` (`closedAt` 채워짐). 이미 마감했으면 최초 마감 시각 유지
- 마감 후에는 지원할 수 없다.

### DELETE `/api/v1/projects/{projectId}` — 삭제 🆕

- 인증: **필수**. **팀장(생성자)만** 가능 — 서버에서 확인한다
- DB에서 지우지 않고 `deleted_at`에 삭제 시각을 기록한다 (`is_deleted`도 함께). 신청·팀원 데이터는 그대로 남는다
- 삭제 후에는 목록·`/my`(개수 포함)·상세 등 모든 조회에서 빠지고, 지원·수락/거절·수정·마감·완료·신청자 조회는 **404**
- 응답: `"프로젝트가 삭제되었습니다."`

| 상태 | 경우 |
|---|---|
| 401 | 로그인 안 함 |
| 403 | 팀장이 아님 (팀원 포함) |
| 404 | 없거나 이미 삭제된 프로젝트 |
| 409 | 완료한 프로젝트 — `"완료한 프로젝트는 삭제할 수 없어요"` |

### POST `/api/v1/projects/{projectId}/applications` — 지원 🆕

- 인증: 필수. 팀장 본인은 불가. 한 프로젝트에 한 번만 (거절돼도 재지원 불가)
- 조건: 모집 중(완료·마감 전, 마감일 당일까지)이고 팀장 포함 인원이 `maxParticipants` 미만

| 필드 | 타입 | 설명 |
|---|---|---|
| `position` | string | 프로젝트에 포지션이 있으면 **그중 하나 필수**, 없으면 무시 |
| `answers` | string[] | 지원 질문 순서대로 답변 (모자라면 빈 답변, 각 2000자 이하) |
| `message` | string | 지원 메시지 (선택, 2000자 이하) |

```json
{ "position": "프론트엔드", "answers": ["React로 3개 프로젝트를 했어요", "주 10시간"], "message": "잘 부탁드려요" }
```

- 응답: `ProjectApplication`
- 400: 본인 프로젝트 / 모집 마감 / 인원 다 참 / 이미 지원 / 포지션 누락·불일치

### GET `/api/v1/projects/{projectId}/applications` — 신청자 목록 🆕

- 인증: 필수, **팀장만** (아니면 400). 최근 신청순, 탈퇴 회원 제외
- 응답: `ProjectApplication[]`

**ProjectApplication**

| 필드 | 설명 |
|---|---|
| `id` | 신청 id |
| `userId`, `nickname`, `avatar`, `field` | 신청자 정보 (`field`: 코딩/디자인/영상편집) |
| `position` | 지원한 포지션 (없으면 null) |
| `message` | 지원 메시지 (없으면 null) |
| `answers` | `{ question, answer }[]` — 지원 **시점의** 질문 문구와 답변 (질문이 나중에 바뀌어도 그대로) |
| `status` | `PENDING` / `ACCEPTED` / `REJECTED` |
| `createdAt` | 신청일 |
| `decidedAt` | 수락/거절한 시각 (없으면 null) |

### PATCH `/api/v1/projects/{projectId}/applications/{applicationId}` — 신청 수락/거절 🆕

- 인증: 필수, **팀장만** (아니면 400)
- 요청: `{ "status": "ACCEPTED" }` 또는 `{ "status": "REJECTED" }`
- 대기 중(PENDING)인 신청만 **한 번** 처리할 수 있다 (다시 처리하면 400). 인원이 다 찼으면 수락 400
- 응답: 처리된 `ProjectApplication`. 수락하면 상세 조회의 `members`·`participants`에 바로 반영된다
- 404: 없는 신청이거나 다른 프로젝트의 신청

---

### DB 변경 (ddl-auto=update로 자동 반영)

`project` 테이블 컬럼 추가 (모두 nullable):

| 컬럼 | 타입(MySQL) |
|---|---|
| `season_year` | int |
| `season_type` | enum('FIRST_HALF','FREE','SECOND_HALF') |
| `cover_color` | varchar(20) |
| `result_url` | varchar(500) |
| `completed_at` | datetime(6) |
| `closed_at` | datetime(6) |
| `deleted_at` | datetime(6) — 삭제 시각. 회원 삭제로 함께 지워질 때도 기록 |

신규 테이블 `project_question`:

| 컬럼 | 타입 |
|---|---|
| `id` | bigint PK auto_increment |
| `project_id` | bigint not null |
| `sort_order` | int not null (0부터) |
| `content` | text not null |

신규 테이블 `project_application` (unique: `project_id` + `user_id`): `id`, `project_id`, `user_id`, `position` varchar(50), `message` text, `status` enum(PENDING/ACCEPTED/REJECTED), `decided_at`, `created_at`, `updated_at`

신규 테이블 `project_application_answer`: `application_id`, `sort_order`, `question` text, `answer` text

> ⚠️ `ddl-auto=update`는 컬럼 **추가만** 하고 기존 컬럼 타입은 바꾸지 않는다.
> `SeasonType`에 값을 추가하면 `season_type` enum 컬럼은 수동 `ALTER TABLE`이 필요하다.

### 아직 없는 기능

- **관심(좋아요)**: 좋아요 테이블·API가 없어 `/my`의 `liked`는 항상 비어 있다.
