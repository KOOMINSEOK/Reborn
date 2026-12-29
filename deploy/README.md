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

- 환경변수는 `server/.env` 를 그대로 올린다 (`PUBLISH_TICKER_SECONDS` 만 뺌).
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

`local.properties` 에 한 줄 (비우면 다시 내 PC 서버 `10.0.2.2:8080`):

```
SERVER_URL=https://reborn-server-xxxx.a.run.app
```

## 아직 개발용인 것

- `SEED_DEV=true`, `IDENTITY_DEV=true` 가 같이 올라간다 — 테스트용. 실서비스 전에 끄고 시드 정리.
- 이메일 인증번호는 Supabase 내장 메일이라 팀 주소로만 간다 (커스텀 SMTP 필요).
