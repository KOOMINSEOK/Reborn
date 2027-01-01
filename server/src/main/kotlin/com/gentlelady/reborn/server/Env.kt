package com.gentlelady.reborn.server

import java.io.File

/** DB 접속 전에 환경을 확정한다. 운영 배포용 .env는 로컬에서 읽지 않는다. */
object Env {
    private const val PRODUCTION_REF = "nrvtiiujwjseddfhgdmv"
    private val values by lazy {
        when (System.getenv("APP_ENV") ?: "development") {
            "test" -> mapOf("APP_ENV" to "test")
            "development" -> {
                check(System.getenv("K_SERVICE") == null) { "Cloud Run은 운영 환경을 명시해야 합니다." }
                val root = if (File("server").isDirectory) File(".") else File("..")
                val public = File(root, "development.properties")
                val secrets = File(root, "server/.env.development")
                check(public.isFile && secrets.isFile) { "개발 설정이 없습니다. docs/DEV_DATABASE.md를 확인하세요." }
                development(parse(public.readText()), parse(secrets.readText()))
            }
            "production" -> production(System.getenv())
            else -> error("알 수 없는 APP_ENV입니다.")
        }
    }

    internal fun development(public: Map<String, String>, secrets: Map<String, String>): Map<String, String> {
        val ref = public["DEV_PROJECT_REF"].orEmpty()
        check(ref.matches(Regex("[a-z0-9]{20}")) && ref != PRODUCTION_REF) { "별도 개발 프로젝트 ID가 필요합니다." }
        check(secrets.keys.none { it in setOf("APP_ENV", "DB_URL", "DB_USER", "SUPABASE_URL") }) {
            "개발 설정에 운영용 접속 항목이 포함되어 있습니다."
        }
        val host = secrets["DB_POOLER_HOST"].orEmpty()
        check(host.matches(Regex("""aws-\d+-[a-z0-9-]+\.pooler\.supabase\.com"""))) { "세션 풀러 호스트를 확인하세요." }
        check(!secrets["DB_PASSWORD"].isNullOrBlank()) { "개발 DB 비밀번호가 필요합니다." }
        return secrets + mapOf(
            "APP_ENV" to "development",
            "SUPABASE_URL" to "https://$ref.supabase.co",
            "DB_USER" to "postgres.$ref",
            "DB_URL" to "jdbc:postgresql://$host:5432/postgres?sslmode=require",
        )
    }

    internal fun production(env: Map<String, String>): Map<String, String> {
        check(env["K_SERVICE"] == "reborn-server" && env["APP_ENV"] == "production") {
            "운영 DB는 지정된 Cloud Run 서비스에서만 사용합니다."
        }
        check(env["SUPABASE_URL"]?.trimEnd('/') == "https://$PRODUCTION_REF.supabase.co" &&
            env["DB_USER"] == "postgres.$PRODUCTION_REF" &&
            env["DB_URL"]?.matches(Regex("""jdbc:postgresql://aws-\d+-[a-z0-9-]+\.pooler\.supabase\.com:5432/postgres(\?sslmode=require)?""")) == true &&
            !env["DB_PASSWORD"].isNullOrBlank()
        ) { "운영 프로젝트와 DB 연결 설정이 일치하지 않습니다." }
        check(listOf("SEED_DEV", "IDENTITY_DEV").none { env[it].equals("true", ignoreCase = true) }) {
            "운영에서는 개발용 시드와 모의 본인인증을 끄세요."
        }
        return env
    }

    fun get(key: String): String? = values[key]

    fun require(key: String): String =
        get(key) ?: error("$key 설정이 필요합니다.")

    fun parse(text: String): Map<String, String> = buildMap {
        for (raw in text.lines()) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#") || "=" !in line) continue
            val key = line.substringBefore("=").trim()
            val value = line.substringAfter("=").trim().trim('"', '\'')
            if (key.isNotEmpty()) put(key, value)
        }
    }
}
