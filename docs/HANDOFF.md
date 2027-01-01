# Reborn 인수인계 (2026-12-29 기준)

다른 AI/개발자가 이어서 작업할 때 먼저 읽을 문서. 코드가 이 문서보다 우선이다 — 적힌 내용이 코드와 다르면 코드를 믿고 이 문서를 고친다.

## 1. 프로젝트 한 줄

생전에 내 기록(피드)을 남기고, 사망 후에는 미리 예약한 "사후 게시글"이 공개되며, 지인들이 고인의 추모 페이지에 추억 글·방명록·화환을 남기는 서비스. 솔로 개발, Android 먼저(iOS는 아직).

## 2. 구조

| 모듈 | 내용 |
|---|---|
| `:shared` | 화면 없는 로직 — Model, UseCase, Repository, ViewModel(MVI), DTO, Koin 모듈, 목업 데이터. 거의 전부 `commonMain` |
| `:composeApp` | 공유 UI — Compose 화면, 디자인 시스템, NavGraph |
| `:androidApp` | Android 진입점(MainActivity, `HomeRoute`, 플랫폼 구현) |
| `:iosApp` | iOS 진입점. **배선 안 됨, 지금 컴파일 안 됨(의도적)** — 사용자가 iOS 작업을 시작하자고 하기 전엔 손대지 말 것 |
| `:server` | Ktor 서버. 앱 모듈에 의존하지 않음(서버 DTO 따로, JSON 이 계약) |

- 앱: Kotlin Multiplatform + Compose Multiplatform, **MVI**(Intent → ViewModel → UseCase → Result → Reducer → State), Koin, Ktor Client(`expectSuccess = true`), kotlinx-datetime, Coil3.
- 서버: Ktor 3.2.3, Kotlin 2.2.21, JVM 17, Gradle 8.11.1, Flyway 11.1.0, HikariCP. ORM 없이 손으로 쓴 SQL(`Db.query/queryFirst/update`).
- 백엔드: **Supabase**(Postgres·Auth·Storage) + Ktor 단일 서버. 서버는 Supabase JWT(JWKS ES256)를 검증만 하고 같은 Postgres 에 직접 붙음. 개발 프로젝트는 public 테이블에 RLS를 적용했다. 운영 환경은 별도 확인이 필요하다.
- 배포: Cloud Run `reborn-server` (GCP 프로젝트 `reborn-516515`, `asia-northeast3`), Cloud Scheduler 가 매분 `/internal/publish-due`, 매일 04시 `/internal/cleanup-uploads` 호출.

### 반드시 읽을 문서
- [개발 로드맵](ROADMAP.md)에서 다음 작업과 완료 이력을, [출시 체크리스트](RELEASE_CHECKLIST.md)에서 출시 후보별 검증 상태를 확인한다. 작업 후 변경된 항목은 두 문서에 각각 반영한다.
- `AI_RULES.md` — 아키텍처 규칙(commonMain 에 Android/iOS 코드 금지, ViewModel 에서 API 직접 호출 금지, 에러는 String 아닌 타입, 색상 토큰 등). `AGENTS.md` 는 Codex 가 자동으로 읽는 지시 파일(이 문서와 AI_RULES.md 를 따르라는 내용).
- `server/README.md` — 서버 실행·설정·엔드포인트·도메인 모델.
- `deploy/README.md` — 배포, 스케줄러, **사망 확인 처리**.

## 3. 지금까지 된 것

서버와 앱 모두 실제 Supabase DB 로 확인한 기능들:

- **회원가입·로그인**: 이메일(Supabase OTP), 카카오(Supabase OAuth PKCE), 네이버(SDK 토큰 → 서버 `POST /auth/naver` 브릿지). 가입 단계(약관 → 비밀번호 → 본인인증 → 아이디). 로그인 유지(Android Keystore 암호화 저장).
- **홈 피드**: 팔로우 최신 + 추천 3:1 섞기. 추천은 `ln(1+좋아요+2*댓글) - 경과초/45000` 정렬(ML 아님). 내 글 포함, 차단 관계 양방향 제외.
- **글쓰기**: 사진 최대 10장 병렬 업로드(서명 URL), 멱등성 키(`clientRequestId`), 생전/사후 글.
- **사후 게시글 예약**(브랜치 `feature/scheduled-posts`, 아래 6절 참고): "사망 확인 후 1일/1주/30일 뒤" 또는 날짜 지정, 예약 목록·삭제·지금 올리기.
- **좋아요·댓글**(게시물·추억 글), **저장(스크랩)·보관함**, **알림**(DB 트리거로 생성, 앱은 폴링), **팔로우·팔로워 목록**, **차단**, **다른 사람 프로필**, **내 프로필 편집**(사진·닉네임·소개).
- **추모 페이지**: 조회, 추억 글 작성(사진), 방명록 작성·무한 스크롤·메시지 탭에서 해당 방명록으로 이동.
- **DM**: 대화 목록, 대화창(3초 폴링), 읽음 처리, 차단 시 차단.
- **검색**: 사람+추모 페이지, 정렬(좋아요/조회수/화환), 랜덤 추천.
- **배포**: 2026-12-03 첫 배포, 배포 서버로 에뮬레이터 확인 완료.

DB 마이그레이션은 `server/src/main/resources/db/migration` V1~V21. V20(사후 예약)까지 실 DB 에 적용돼 있음.

### 문단 사이 사진 삽입과 전체 보기 (feature/feed-block-editor)

- 사용자가 기존 디자인을 유지한 블로그식 작성·읽기를 요청해 홈과 내 프로필에 전체 보기를 연결했다.
- 개발 DB에는 V21까지 적용했다. 운영 DB는 이번 작업에서 접속하지 않았다. 운영 반영 및 재배포 전에는 운영 앱의 사진 배치 저장을 보장할 수 없다.
- 사진 i는 문단 i와 i+1 사이에 있다. 빈 문단도 보존한다. 기존 글은 사진을 먼저 표시한다.
- `fd8aeaf` 기준 서버 28개·공유 모듈 94개 테스트 통과, 디버그 APK 빌드 성공. 에뮬레이터에서 한글 조합 중 사진 삽입, 연속 삽입, 삭제 후 본문 연결, 홈·내 프로필 샘플 글 전체 보기를 확인했다.
- 다음은 개발 앱 재빌드와 테스트 글 저장 후 재조회 순서 검증이다. 서버 실행과 재배포는 사용자에게 먼저 확인한다.

## 4. 남은 것 / 필요한 기능

확실히 남은 것(코드로 확인함):

1. **예약 게시글 배포 확인** — `feature/scheduled-posts`는 PR #49로 main에 머지됐다(`c015103`). 실제 배포 버전은 별도 확인이 필요하다.
2. **사망 신고·확인 절차** — 지금은 운영자가 `POST /internal/deceased/{handle}` 를 직접 부름. 누가 신고하는지(지정인/가족), 어떤 서류로 확인하는지 **기획 미정 → 사용자에게 물어볼 것**.
3. **리마인드**(사후 메시지 발송) — 서버 없음, 화면엔 "준비 중".
4. **예약 글 수정** — 글쓰기 화면이 기존 글을 열 수 없어서 메뉴를 빼 둠.
5. **추모 페이지 만들기** 앱 연동 — 서버 `POST /memorials` 는 있음. 메모리얼 탭은 `DEMO_MEMORIAL_ID` 고정.
6. **화환 구매·결제** — 화면 목업만, 서버는 `wreaths` 표만 있음.
7. **푸시 알림(FCM)**, 알림 설정 스위치(목업), DM 실시간·사진 전송.
8. **비공개 계정 팔로우 요청** — 지금은 403 `private_account`.
9. 댓글 길이 제한(서버), Google 로그인(키 없음), 본인인증 실제 업체 연동(지금은 개발용 대역 `IDENTITY_DEV=true`), 이메일 가입용 커스텀 SMTP.
10. 보관함 화면(`ArchiveScreen`)이 `ArchiveState.message` 를 화면에 안 띄움.
11. 게시글 공개 범위(전체/팔로워/지정 팔로워) — 화면에만 있고 서버 미지원.
12. iOS 배선, 출시 전 시드 데이터 정리(`SEED_DEV` 끄고 시드 행 삭제).

## 5. 만들기 전에 사용자에게 물어볼 것 (기획 미정)

- **추모 페이지 팔로우 / "내 추모 페이지"**: 추모 페이지는 다른 사람이 만드는 거라 개념이 모호해서 보류. 서버엔 `memorial_follows` 가 있지만 앱엔 연결 안 함.
- **사망 신고 절차**(위 4-2).

## 6. 사후 게시글 규칙 (최근 변경, 헷갈리기 쉬움)

- 사후 글은 **작성자의 사망이 확인된 뒤에만** 공개된다(약관 제2조).
- `profiles.deceased_at` = 사망 확인 시각. `posts.publish_after_days` = 사망 확인 후 N일. 날짜를 고른 글은 `publish_at` 을 쓰고, 그날이 지나도 사망 확인 전이면 공개 안 함.
- 발행은 `PublishService.publishDue()` 하나에서만 함. 시점 없는 사후 글은 서버가 400 으로 거절.
- "지금 올리기"는 본인이 살아서 올리는 것이므로 생전 글(`is_posthumous=false`)로 공개.
- 사망 확인을 다시 불러도 처음 시각을 유지, 취소해도 이미 공개된 글은 되돌리지 않음.

## 7. 주의 사항

**DB·배포**
- 2027-01-01 Ribborn 조직의 서울 리전에 `reborn-dev`를 생성했다. 개발 프로젝트 ID는 `ygxysmygcpmiugdlzbys`다. 이 PC의 `development.properties`에 공개 키와 ID를 저장했다. 개발 서버에서 Flyway V1~V21 적용과 /health 연결 확인 완료. 개발 DB 직접 조회 차단 및 비공개 이미지 서명 검증 완료. 서버 API에서 임시 계정으로 검증했으며 앱 재빌드와 기기 검증은 남아 있다. 개발 환경에는 테스트 자료만 사용한다.
- `feature/dev-db-isolation`에서는 [개발 전용 Supabase 설정](DEV_DATABASE.md)을 사용한다. 이전 브랜치는 로컬 실행만으로 공유 DB에 Flyway를 적용할 수 있으므로 실행 전 브랜치를 확인한다. 적용된 마이그레이션은 수정하지 않고 새 번호로 추가한다.
- 카운트(좋아요·댓글 수 등)는 **DB 트리거**가 관리. 코드에서 직접 UPDATE 하지 말 것.
- 시드 데이터는 `SeedData.VERSION` 이 바뀔 때만 다시 돈다. 시드 계정은 GoTrue 로그인이 안 될 수 있어서, 테스트는 admin API 로 임시 계정을 만들고 끝나면 지운다.
- 서버 jar 는 `shadowJar` 의 `mergeServiceFiles` 가 꼭 필요(없으면 Flyway 가 마이그레이션을 못 찾음). Cloud Run 앞단은 빈 POST 에 411 → `Content-Length: 0` 붙일 것.
- 서버 시간을 기준으로 할 것 — 개발 PC 시계가 몇 초 느린 적이 있음(JWT leeway 60초 둔 이유).

**비밀값** (저장소에 없음, 절대 커밋 금지)
- `server/.env`는 운영 배포 전용이다. 배포 스크립트가 개발 시드와 모의 본인인증을 끈다. 본인인증 업체 미연동 상태이므로 배포 전에 가입 영향 확인이 필요하다.
- `development.properties`는 개발 프로젝트 ID와 공개 키, `server/.env.development`는 개발 서버 전용 비밀값을 담는다. 디버그 앱은 별도 패키지(`.dev`)로 에뮬레이터의 `10.0.2.2:18080`을 사용한다.
- `local.properties`의 `SERVER_URL`은 배포판 HTTPS 주소다. 소셜 로그인 설정은 별도 확인한다.
- 카카오 REST 키·시크릿은 Supabase 대시보드에 있음. 네이버 앱은 "개발 중"이라 등록된 아이디만 로그인 가능.

**앱 코드 관례**
- 레포지토리는 로그인 안 했거나 서버가 꺼져 있으면 목업으로 떨어지는 패턴(`runCatching { api.x() }.getOrElse { mock }`). 쓰기 동작은 목업 폴백 없음. "로그인 없이 둘러보기"는 목업 데이터.
- 목업은 기능별 `{Feature}MockData.kt` 에. `MockDataSource.kt` 에는 새로 추가하지 말 것.
- 사용자에게 보이는 문구, 코드 주석, 커밋 메시지는 **한국어**.
- 일부러 단순하게 둔 곳엔 `// ponytail:` 주석(한계와 나중에 바꿀 방법)이 붙어 있음. 최소한으로 만드는 스타일 — 요청 안 한 추상화·설정 추가 금지.

**작업 방식**
- `main` 에서 바로 작업하지 말고 `feature/...` 브랜치 → 커밋 → push. **PR 은 사용자가 GitHub 웹에서 만들고 머지**(gh CLI 없음). 머지는 일반 merge commit.
- "머지했어"라고 해도 `git fetch` 후 `origin/main` 에 실제로 들어갔는지 확인하고 나서만 브랜치 삭제.
- 서버 코드를 바꿨으면 머지 후 재배포가 필요하다고 사용자에게 알려줄 것.

## 8. 실행·테스트

- Android 화면이나 동작을 변경하면 에이전트가 직접 디버그 APK를 빌드하고 `Medium_Phone_API_36.0` 에뮬레이터에서 변경한 흐름을 확인한다. 실행이 막히면 확인한 범위와 원인을 구분해 보고한다.

```powershell
# 개발 서버 (별도 개발 프로젝트 및 사용자 승인 필요, 포트 18080)
./gradlew.bat :server:run

# 전체 테스트 + 앱 빌드 (약 3~4분)
./gradlew.bat :server:test :shared:testDebugUnitTest :androidApp:assembleDebug --parallel --continue

# 배포 (main 에서, gcloud 로그인 필요)
powershell -ExecutionPolicy Bypass -File deploy/deploy-server.ps1
```

- 환경: Windows. C 드라이브가 좁아서 `GRADLE_USER_HOME=D:\Gradle`, `ANDROID_AVD_HOME=D:\Android\avd` (사용자 환경변수). 에뮬레이터 AVD 이름 `Medium_Phone_API_36.0`.
- Git Bash 에서 adb 쓸 땐 `MSYS_NO_PATHCONV=1`. `adb input text` 는 한글 입력 불가.
- 최근 테스트 결과(2026-12-19): 서버 28개, shared 92개 전부 통과, 디버그 APK 빌드 성공.
