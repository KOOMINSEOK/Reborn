# Reborn Server

Reborn 앱의 API 서버. Kotlin + Ktor (JVM 17).

## 실행 및 설정

먼저 [개발 DB 설정 안내](../docs/DEV_DATABASE.md)를 확인한다. 사용자 승인 후 프로젝트 루트에서 `./gradlew.bat :server:run`을 실행한다. 개발용 주소는 http://127.0.0.1:18080/health 이다.

- 개발은 `development.properties`와 `server/.env.development`만 읽는다. 새 프로젝트 설정이 없거나 기존 프로젝트 ID가 들어 있으면 접속 전에 중단한다.
- 운영 전용 `server/.env`는 배포 스크립트에서만 읽는다. 기존 DB 변경과 재배포는 별도 승인이 필요하다.
- 서버 테스트는 `APP_ENV=test`로 두 환경에서 분리한다.

## 엔드포인트

| 메서드 | 경로 | 인증 | 설명 |
|---|---|---|---|
| GET | `/health` | — | 상태 + DB 연결 여부 |
| GET | `/me` | Bearer | 토큰의 사용자 id / email |
| **프로필** | | | |
| GET | `/me/profile` | Bearer | 내 프로필 (bio·avatar·is_private·팔로워/팔로잉 수) |
| PATCH | `/me/profile` | Bearer | 부분 수정. 핸들 중복 시 409 |
| GET | `/users/{id}` | Bearer | 공개 프로필 (`followedByMe`·`blockedByMe` 포함) |
| GET | `/users/{id}/followers` | Bearer | 팔로워 목록 |
| GET | `/users/{id}/following` | Bearer | 팔로잉 목록 |
| **내 프로필 글 (posts)** | | | 인스타식. 생전/생후(`isPosthumous`) 분류 |
| POST | `/posts` | Bearer | 글 작성 (`publishAt` 지정 시 사후 발행 예약) |
| GET | `/posts/{id}` | Bearer | 글 상세 (`liked` 포함) |
| GET | `/feed?offset=&limit=` | Bearer | 팔로우한 사람 ∪ 추천 (3:1 인터리브) |
| POST/DELETE | `/posts/{id}/like` | Bearer | 좋아요 → `{liked, likeCount}` |
| GET/POST | `/posts/{id}/comments` | Bearer | 댓글 목록 / 작성 |
| DELETE | `/post-comments/{id}` | Bearer | 본인 댓글 삭제 |
| **팔로우 (사람↔사람)** | | | |
| POST/DELETE | `/users/{id}/follow` | Bearer | 팔로우 / 언팔로우 |
| POST/DELETE | `/users/{id}/block` | Bearer | 차단 / 차단해제 (차단 시 양방향 팔로우도 끊김) |
| GET | `/blocks` | Bearer | 내가 차단한 사용자 목록 |
| **추모 페이지 (memorials)** | | | 타인이 개설. 히스토리·방명록이 붙음 |
| POST | `/memorials` | Bearer | 추모 페이지 개설 |
| GET | `/memorials/{id}` | Bearer | 조회 |
| POST/DELETE | `/memorials/{id}/follow` | Bearer | 추모 페이지 팔로우 |
| POST/GET | `/memorials/{id}/history` | Bearer | 히스토리(추억) 글 작성 / 목록 |
| GET | `/history/{id}` | Bearer | 히스토리 글 상세 |
| POST/DELETE | `/history/{id}/like` | Bearer | 히스토리 좋아요 |
| GET/POST | `/history/{id}/comments` | Bearer | 히스토리 댓글 |
| DELETE | `/history-comments/{id}` | Bearer | 본인 히스토리 댓글 삭제 |
| POST/GET | `/memorials/{id}/guestbook` | Bearer | 방명록 작성 / 목록 |
| DELETE | `/guestbook/{id}` | Bearer | 본인 방명록 삭제 |
| POST | `/internal/publish-due` | `X-Internal-Secret` | 예약(생후) 글 발행 — Cloud Scheduler 용 |

`/me` 호출 예:

```bash
curl 127.0.0.1:18080/me -H "Authorization: Bearer <앱에서 받은 Supabase 액세스 토큰>"
```

이미지는 서버를 거치지 않는다: 앱이 Supabase Storage 에 직접 업로드하고
그 URL 을 `imageUrl` 로 넘긴다.

## 인증 동작

Supabase 가 발급한 JWT 를 `SUPABASE_URL/auth/v1/.well-known/jwks.json` 의 공개키로 검증한다
(ES256, 비대칭). 서버는 시크릿을 보관하지 않으며 키 회전에 자동 대응한다.

DB 마이그레이션 `V2__auth.sql` 는 `profiles.id` 를 `auth.users` 에 FK 로 연결하고,
가입 시 임시 프로필(`user_<uuid>`)을 자동 생성하는 트리거를 건다.

## 도메인 모델

- **posts** — 내 프로필에 쓰는 내 글. 생전/생후 분류. **홈 피드**가 이걸 보여준다.
- **memorials** — 타인이 개설한 특정 고인의 추모 페이지.
- **memorial_history** — 추모 페이지에 친구·가족이 올리는 추억 글.
- **follows** — 사람 ↔ 사람 (피드 개인화). **memorial_follows** — 사람 → 추모 페이지.

`GET /feed` = 팔로우한 사람의 최신글 ∪ 추천글(비팔로우·비공개아님·시간감쇠 랭킹)을 3:1 로 섞음.
추천 랭킹은 결정적(`ln(1+likes+2*comments) - age/45000`)이라 offset 페이지네이션이 일관된다.

좋아요/댓글 로직은 posts·memorial_history 가 동일 구조라 `InteractionRepo` 한 클래스로 재사용한다.
모든 카운트(`like_count`·`comment_count`·`follower_count`)는 DB 트리거가 관리 — 코드가 직접 안 건드림.

마이그레이션: V1 profiles · V2 auth · V3 feed(초안) · V4 post 상호작용 · V5 모델 정리(posts↔프로필, 사람 팔로우, 히스토리 분리) · V6 방명록 · V7 차단 · V8 프로필 bio.

가입 트리거가 만드는 임시 핸들 `user_<uuid>` 는 온보딩에서 `PATCH /me/profile` 로 바꾼다.

`GET /feed` 는 양방향 차단 관계인 사용자의 글을 제외한다 (내가 차단했거나 나를 차단한 경우 모두).

## 예약발행 (생후 게시글)

`POST /posts` 에 `publishAt` 을 주면 `status=scheduled` 로 저장된다. 발행은:
- **프로덕션**: Cloud Scheduler 가 매분 `POST /internal/publish-due` (헤더 `X-Internal-Secret: $INTERNAL_SECRET`) 호출
  ```bash
  gcloud scheduler jobs create http reborn-publish-due \
    --schedule="* * * * *" --uri="https://<서버>/internal/publish-due" \
    --http-method=POST --headers="X-Internal-Secret=<시크릿>"
  ```
- **로컬 개발**: `server/.env.development` 에 `PUBLISH_TICKER_SECONDS=30` → 서버가 30초마다 직접 실행
  (인스턴스 여러 개면 티커 끄고 Scheduler 만 — 중복 방지)

발행 시 `created_at` 을 현재로 갱신 → 피드에 새 글로 뜬다.

## 테스트

```bash
./gradlew :server:test
```
