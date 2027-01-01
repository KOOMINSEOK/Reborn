# 서버를 Cloud Run 에 올린다 (무료 한도 안: 최소 인스턴스 0, 최대 1).
# 먼저 한 번: deploy/README.md 의 "처음 한 번" 단계.
# 실행: powershell -ExecutionPolicy Bypass -File deploy/deploy-server.ps1
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
$region = 'asia-northeast3'   # 서울
$service = 'reborn-server'

# 1) 서버 jar (Dockerfile 은 이걸 복사만 한다)
& "$root\gradlew.bat" -p $root :server:buildFatJar -q
if ($LASTEXITCODE -ne 0) { throw 'jar 빌드 실패' }

# 2) server/.env → Cloud Run 환경변수 파일 (임시, 커밋 안 됨)
#    PUBLISH_TICKER_SECONDS 는 뺀다: 인스턴스가 0 으로 잠들면 티커가 안 돌아서 Cloud Scheduler 가 대신 부른다
$skip = @('PUBLISH_TICKER_SECONDS', 'PORT', 'APP_ENV', 'SEED_DEV', 'IDENTITY_DEV')
$yaml = Get-Content "$root\server\.env" -Encoding UTF8 |
    Where-Object { $_ -match '^\s*([A-Z0-9_]+)\s*=(.*)$' -and $skip -notcontains $Matches[1] } |
    ForEach-Object {
        $null = $_ -match '^\s*([A-Z0-9_]+)\s*=(.*)$'
        $v = $Matches[2].Trim().Trim('"').Trim("'")
        "$($Matches[1]): '$($v -replace "'", "''")'"
    }
$yaml = @($yaml) + @("APP_ENV: 'production'", "SEED_DEV: 'false'", "IDENTITY_DEV: 'false'")
$envFile = Join-Path $env:TEMP 'reborn-cloudrun-env.yaml'
[IO.File]::WriteAllLines($envFile, [string[]]$yaml)

try {
    # 3) 빌드(Cloud Build) + 배포. --source 는 server/ 의 Dockerfile 로 이미지를 만든다
    gcloud run deploy $service `
        --source "$root\server" `
        --region $region `
        --allow-unauthenticated `
        --min-instances 0 --max-instances 1 `
        --memory 512Mi --cpu 1 `
        --env-vars-file $envFile `
        --quiet
    if ($LASTEXITCODE -ne 0) { throw '배포 실패' }
} finally {
    Remove-Item $envFile -Force   # 시크릿이 담겨 있어서 바로 지운다
}

$url = gcloud run services describe $service --region $region --format 'value(status.url)'
Write-Host "`n배포 주소: $url"
Write-Host "앱에서 쓰려면 local.properties 에 SERVER_URL=$url"
