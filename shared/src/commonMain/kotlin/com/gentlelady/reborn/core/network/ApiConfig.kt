package com.gentlelady.reborn.core.network

object ApiConfig {
    var BASE_URL = "http://10.0.2.2:18080"
        private set
    var SUPABASE_URL = "https://unconfigured.invalid"
        private set
    var SUPABASE_ANON_KEY = ""
        private set
    var loginScheme = "com.gentlelady.reborn"
        private set

    /** 앱 진입점에서 세션을 읽기 전에 서버와 인증 대상을 함께 선택한다. */
    fun configure(server: String, auth: String, publicKey: String, development: Boolean) {
        require(development || server.startsWith("https://")) { "배포 서버의 HTTPS 주소가 필요합니다." }
        BASE_URL = server.trimEnd('/')
        SUPABASE_URL = auth
        SUPABASE_ANON_KEY = publicKey
        loginScheme = if (development) "com.gentlelady.reborn.dev" else "com.gentlelady.reborn"
    }
}
