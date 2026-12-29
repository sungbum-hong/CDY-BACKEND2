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
| 403 | 권한 부족 (어드민 API) |
| 404 | 없는 리소스 / 삭제된 리소스 |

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
| `openTalkUrl` | string \| null | **프로젝트 생성자에게만** 값이 내려가고 그 외(다른 회원, 비로그인)는 `null` |
| `likes` | number | |
| `tags` | string[] | 기술 스택 (요청의 `skills`) |
| `positions` | string[] | 모집 포지션 |
| `author` | string | 작성자 닉네임 |
| `authorUsername` | string | 작성자 username(이메일) |
| `participants` | number | 현재 항상 1 |
| `seasonYear` | number \| null | 🆕 예: `2027` |
| `seasonType` | SeasonType \| null | 🆕 |
| `coverColor` | CoverColor \| null | 🆕 |
| `resultUrl` | string \| null | 🆕 완료 시 등록한 결과물 링크 |
| `completedAt` | string \| null | 🆕 완료 처리 시각(ISO-8601). `null`이면 진행 중 |
| `questions` | string[] | 🆕 지원 질문(최대 3개, 순서대로). 새 질문 데이터가 없으면 기존 `question`을 `[question]`으로, 그것도 없으면 `[]` |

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

- 인증: 선택 (비로그인 가능). 토큰을 보내면 본인이 만든 프로젝트에만 `openTalkUrl`이 채워진다.
- 정렬: 최신 생성순. 삭제된 프로젝트 제외.
- 응답: `ResponseProject[]`

### GET `/api/v1/projects/my` — 마이페이지 프로젝트 목록 🆕

- 인증: **필수** (비로그인 401)
- 각 목록은 `ResponseProject[]` (최신 생성순). 본인 프로젝트이므로 `openTalkUrl`이 채워진다.

| 필드 | 설명 |
|---|---|
| `counts.all` | 아래 목록 합집합의 프로젝트 수 (같은 프로젝트가 여러 목록에 있어도 1개) |
| `counts.ongoing` / `ongoing` | 내가 만든 프로젝트 중 미완료(`completedAt == null`) |
| `counts.completed` / `completed` | 내가 만든 프로젝트 중 완료 |
| `counts.applied` / `applied` | 내가 지원한 프로젝트 — ⚠️ 지원 데이터가 아직 없어 **항상 0 / []** |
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

- 인증: 선택. `openTalkUrl`은 생성자에게만.
- 응답: `ResponseProject`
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

신규 테이블 `project_question`:

| 컬럼 | 타입 |
|---|---|
| `id` | bigint PK auto_increment |
| `project_id` | bigint not null |
| `sort_order` | int not null (0부터) |
| `content` | text not null |

> ⚠️ `ddl-auto=update`는 컬럼 **추가만** 하고 기존 컬럼 타입은 바꾸지 않는다.
> `SeasonType`에 값을 추가하면 `season_type` enum 컬럼은 수동 `ALTER TABLE`이 필요하다.

### 아직 없는 기능 (백엔드 데이터 없음)

- **프로젝트 지원 / 승인**: 지원 테이블·API가 없어 "승인된 멤버"를 판별할 수 없다.
  그래서 `openTalkUrl`은 지금 생성자에게만 내려간다 (`ProjectService.canViewOpenTalk`에서 확장).
- **관심(좋아요)**: 좋아요 테이블·API가 없어 `/my`의 `liked`는 항상 비어 있다.
