package com.gentlelady.reborn.server

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertFailsWith

class EnvTest {
    private val devRef = "abcdefghijklmnopqrst"
    private val prodRef = "nrvtiiujwjseddfhgdmv"
    private val secrets = mapOf("DB_POOLER_HOST" to "aws-0-ap-northeast-2.pooler.supabase.com", "DB_PASSWORD" to "test")

    @Test
    fun testModeIgnoresAllConnections() {
        assertEquals("test", Env.get("APP_ENV"))
        for (key in listOf("DB_URL", "SUPABASE_URL", "SUPABASE_SECRET_KEY", "SEED_DEV")) assertNull(Env.get(key))
    }

    @Test
    fun developmentUsesOneProjectForDatabaseAndAuth() {
        val values = Env.development(mapOf("DEV_PROJECT_REF" to devRef), secrets)
        assertEquals("postgres.$devRef", values["DB_USER"])
        assertEquals("https://$devRef.supabase.co", values["SUPABASE_URL"])
        assertEquals("jdbc:postgresql://aws-0-ap-northeast-2.pooler.supabase.com:5432/postgres?sslmode=require", values["DB_URL"])
    }

    @Test
    fun rejectsProductionAndMixedSettingsBeforeConnection() {
        val public = mapOf("DEV_PROJECT_REF" to devRef)
        for (ref in listOf(prodRef, "", "bad")) {
            assertFailsWith<IllegalStateException> { Env.development(mapOf("DEV_PROJECT_REF" to ref), secrets) }
        }
        for (key in listOf("DB_USER", "DB_URL", "SUPABASE_URL", "APP_ENV", "DB_POOLER_HOST", "DB_PASSWORD")) {
            assertFailsWith<IllegalStateException> { Env.development(public, secrets + (key to "")) }
        }
    }

    @Test
    fun productionRequiresDeploymentAndMatchingProject() {
        val env = mapOf(
            "APP_ENV" to "production", "K_SERVICE" to "reborn-server",
            "DB_URL" to "jdbc:postgresql://aws-0-ap-northeast-2.pooler.supabase.com:5432/postgres",
            "DB_USER" to "postgres.$prodRef", "DB_PASSWORD" to "test",
            "SUPABASE_URL" to "https://$prodRef.supabase.co",
        )
        assertEquals(env, Env.production(env))
        for (key in listOf("K_SERVICE", "DB_USER", "DB_URL", "SUPABASE_URL", "IDENTITY_DEV", "SEED_DEV")) {
            assertFailsWith<IllegalStateException> { Env.production(env + (key to "true")) }
        }
    }

    @Test
    fun parsesPairsCommentsAndQuotes() {
        val parsed = Env.parse(
            """
            # 주석
            SUPABASE_URL=https://x.supabase.co

            DB_PASSWORD="p@ss:word"
            DB_USER='postgres'
            NOT A PAIR
            """.trimIndent(),
        )

        assertEquals("https://x.supabase.co", parsed["SUPABASE_URL"])
        assertEquals("p@ss:word", parsed["DB_PASSWORD"])
        assertEquals("postgres", parsed["DB_USER"])
        assertNull(parsed["NOT A PAIR"])
        assertEquals(3, parsed.size)
    }
}
