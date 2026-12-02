package com.gentlelady.reborn.core.network

object ApiConfig {
    /**
     * 기본값 = Android 에뮬레이터에서 본 호스트 PC 의 localhost.
     * 배포 서버를 쓸 땐 앱이 시작할 때(첫 요청 전) 바꾼다 — Android 는 local.properties 의 SERVER_URL.
     */
    var BASE_URL = "http://10.0.2.2:8080"

    /** Supabase Auth (로그인/토큰 갱신). URL·publishable 키는 공개돼도 안전. */
    const val SUPABASE_URL = "https://nrvtiiujwjseddfhgdmv.supabase.co"
    const val SUPABASE_ANON_KEY = "sb_publishable_fGZPHXTXJOHk5l20jdWwbQ_s5cICiMu"
}
