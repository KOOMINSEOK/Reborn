# 서버 배포 (무료 플랜)

Cloud Run(최소 인스턴스 0) + Supabase 무료 플랜. 요청이 없으면 서버가 잠들어 0원이고, 잠든 뒤 첫 요청만 몇 초 느리다.

## 처음 한 번

1. **Supabase 프로젝트 깨우기** — 무료 플랜은 일주일 동안 접속이 없으면 일시정지된다. 대시보드에서 Restore.
2. **Google Cloud** — https://console.cloud.google.com 에서 프로젝트 만들기 + 결제 계정 연결(카드 등록, 무료 한도 안이면 청구 0).
   - 결제 → 예산 및 알림에서 예산 1,000원짜리 알림을 걸어 두면 안심.
3. **gcloud 설치** — https://cloud.google.com/sdk/docs/install , 그다음:
   ```powershell
   gcloud auth login
   gcloud config set project <프로젝트 ID>
   gcloud services enable run.googleapis.com cloudbuild.googleapis.com artifactregistry.googleapis.com cloudscheduler.googleapis.com
   ```

## 배포 (코드 바꿀 때마다)

```powershell
powershell -ExecutionPolicy Bypass -File deploy/deploy-server.ps1
```

- 운영 전용 `server/.env`를 사용한다. 배포 스크립트는 `APP_ENV=production`, `SEED_DEV=false`, `IDENTITY_DEV=false`를 강제하고 로컬 티커와 포트를 제외한다. 실제 본인인증 연동 전에는 모의 인증을 사용하던 가입 흐름이 중단되므로 배포 전에 확인한다.
- 끝나면 배포 주소(`https://reborn-server-xxxx.a.run.app`)를 출력한다.

## 예약 발행·사진 정리 스케줄 (처음 한 번)

서버가 잠들면 서버 안 타이머가 안 돌아서, Cloud Scheduler 가 깨워서 부른다 (작업 3개까지 무료).

```powershell
$url = gcloud run services describe reborn-server --region asia-northeast3 --format 'value(status.url)'
$secret = '<server/.env 의 INTERNAL_SECRET>'
gcloud scheduler jobs create http reborn-publish-due --location asia-northeast3 --schedule '* * * * *' --http-method POST --uri "$url/internal/publish-due" --headers "X-Internal-Secret=$secret"
gcloud scheduler jobs create http reborn-cleanup-uploads --location asia-northeast3 --schedule '0 4 * * *' --time-zone 'Asia/Seoul' --http-method POST --uri "$url/internal/cleanup-uploads" --headers "X-Internal-Secret=$secret"
```

매분 발행 작업이 서버를 깨우므로 실제로는 거의 계속 켜져 있다 — 요청 처리 시간만 과금이라 무료 한도 안.
예약 발행이 1분 늦어도 되면 `*/5 * * * *` 로 바꿔 더 아낄 수 있다.

## 사망 확인 처리 (사후 글 공개)

사후 글은 작성자의 사망이 확인되기 전에는 공개되지 않는다. 확인 절차를 마친 뒤 운영자가 직접 부른다.
부른 시각부터 "사망 후 N일" 을 센다. 핸들을 한 번 더 확인할 것 — 취소해도 이미 공개된 글은 되돌아오지 않는다.

```powershell
$url = '<배포 주소>'; $secret = '<server/.env 의 INTERNAL_SECRET>'
Invoke-RestMethod -Method Post   "$url/internal/deceased/<핸들>" -Headers @{ 'X-Internal-Secret' = $secret }   # 확인
Invoke-RestMethod -Method Delete "$url/internal/deceased/<핸들>" -Headers @{ 'X-Internal-Secret' = $secret }   # 잘못 눌렀을 때 취소
```

## 앱을 배포 서버에 붙이기

배포판에는 `local.properties`에 HTTPS 주소를 설정한다. 디버그 앱은 이 주소를 읽지 않고 개발 서버 `10.0.2.2:18080`을 사용한다.

```
SERVER_URL=https://reborn-server-xxxx.a.run.app
```

## 아직 개발용인 것

- 기존 배포의 시드 데이터와 운영 설정은 별도 점검한다. 새 스크립트는 플래그만 끄며 기존 행을 지우지 않는다.
- 이메일 인증번호는 Supabase 내장 메일이라 팀 주소로만 간다 (커스텀 SMTP 필요).
