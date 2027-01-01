# 개발용 Supabase 연결

기존 프로젝트는 운영 대상으로 유지한다. 기존 데이터, 사용자, 파일이나 키를 개발 프로젝트로 복사하지 않는다. 기존 브랜치와 이미 설치된 구버전 앱에는 이 보호 장치가 없다.

## 처음 한 번

1. Ribborn 조직에서 이미 생성된 [reborn-dev](https://supabase.com/dashboard/project/ygxysmygcpmiugdlzbys)를 선택한다. 서울 리전과 프로젝트 ID를 확인한다. 기존 프로젝트와 다른 DB 비밀번호를 사용한다.
2. 아래 두 파일이 없을 때만 예시를 복사한다. 실제 파일은 Git에서 제외된다. 채팅이나 이슈에 비밀값을 붙여 넣지 않는다.

```powershell
if (!(Test-Path development.properties)) { Copy-Item development.properties.example development.properties }
if (!(Test-Path server/.env.development)) { Copy-Item server/.env.development.example server/.env.development }
```

3. 루트 `development.properties`에 개발 프로젝트 ID(`DEV_PROJECT_REF`, URL의 첫 20자 호스트 이름)와 개발 공개 키(`DEV_PUBLISHABLE_KEY`, `sb_publishable_`로 시작)를 넣는다. 값에 따옴표를 붙이지 않는다.
4. `server/.env.development`에 같은 프로젝트의 세션 풀러 호스트(`DB_POOLER_HOST`, 주소에서 포트와 사용자명을 제외한 호스트명), DB 비밀번호(`DB_PASSWORD`), 서버 전용 키(`SUPABASE_SECRET_KEY`)를 입력한다. 사용자명은 `postgres.<개발 ID>`, 포트는 5432다. 개발용 인증과 시드는 기본적으로 꺼져 있다.
5. 소셜 로그인을 시험할 때만 개발 프로젝트에 별도 제공자 설정과 `com.gentlelady.reborn.dev://login-callback`을 등록한다. 내부 작업 테스트도 별도 `INTERNAL_SECRET`을 사용한다.

## 환경별 동작

| 대상 | 설정 | 연결 |
|---|---|---|
| Android 디버그 | 개발 공개 설정 | 별도 앱 `com.gentlelady.reborn.androidApp.dev`, 에뮬레이터에서 `10.0.2.2:18080` 사용. 설정이 비면 개발 인증 불가 |
| 로컬 서버 | 기본 development | `127.0.0.1:18080`. 개발 ID로 DB 사용자와 인증·저장소 주소를 함께 구성한다. 기존 `server/.env`와 시스템 DB 접속값은 읽지 않는다 |
| 서버 단위 테스트 | test | 설정 파일을 무시하고 DB 없이 실행 |
| Android 배포판 | 기존 공개 설정과 `local.properties`의 HTTPS `SERVER_URL` | 기존 앱과 운영 인증 |
| Cloud Run | production | 지정된 서비스 및 기존 프로젝트의 세션 풀러만 허용 |

## 최초 검증

- 서버 실행은 사용자 확인 후 진행한다. 프로젝트 ID와 풀러 호스트를 대시보드에서 대조한다. 첫 실행 시 Flyway가 대상 DB에 V1~V21을 적용한다.
- 승인 후 `./gradlew.bat :server:run`을 실행한다. `http://127.0.0.1:18080/health`의 DB 상태가 `connected`인지 확인한다. 개발 프로젝트에서 마이그레이션 이력, `posts.paragraphs`, `images` 버킷을 확인한다.
- 디버그 APK를 다시 빌드해 개발 전용 테스트 계정으로 로그인한다. 가상 데이터로 사진 업로드와 문단 순서 재조회를 확인한다. V9는 공개 버킷을 생성하므로 실제 개인정보와 개인 사진은 사용하지 않는다.
- 운영 반영은 별도 승인 후 진행한다. 로컬에서 운영 설정을 복사하거나 기존 DB로 대체하지 않는다.

## 개발 환경 보안 적용 기록

2027-01-01에 reborn-dev만 대상으로 [직접 접근 제한 SQL](../server/dev-only/lock_down_data_api.sql)을 적용했다. 기존 Flyway V1~V21과 분리했다. 새 개발 환경을 구성할 때는 프로젝트 ID를 확인하고 Flyway 이후 이 SQL과 Storage의 images 버킷 비공개 설정을 적용한다. 이후 새 테이블도 RLS 활성화와 API 권한 검사를 진행한다.

- public 테이블의 anon·authenticated 직접 접근을 차단한다. Ktor는 테이블 소유자로 접속하므로 서버의 사용자별 조회 조건이 계속 필요하다.
- 업로드 응답의 imageUrl은 기존 형식의 저장 식별자다. 개발 서버가 조회 권한을 확인한 응답의 이미지 필드에만 유효기간 300초의 서명 주소를 발급한다. 이 주소는 만료 전까지 소지자가 이용할 수 있으므로 로그에 남기지 않는다.
- DB 권한과 버킷 설정은 운영에 적용하지 않았다. 운영용 코드는 기존 응답 방식을 유지한다. 운영 전환 전 클라이언트 캐시, 만료 시 재요청, 기존 사진 호환성을 검증한다.
