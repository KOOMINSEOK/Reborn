package com.gentlelady.reborn.server.upload

import com.gentlelady.reborn.server.Env
import com.gentlelady.reborn.server.plugins.userId
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.response.header
import io.ktor.server.response.respond
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.encodeToJsonElement
import java.util.UUID

/** 조회 권한 검사가 끝난 DTO에만 사용한다. 업로드 응답과 DB에는 만료되는 주소를 넣지 않는다. */
internal suspend inline fun <reified T : Any> ApplicationCall.respondWithImages(
    value: T,
    status: HttpStatusCode = HttpStatusCode.OK,
) {
    if (Env.get("APP_ENV") != "development") {
        respond(status, value)
        return
    }
    val viewer = userId()
    val payload = Json.encodeToJsonElement(value)
    val result = withContext(Dispatchers.IO) {
        signImageFields(payload, Env.require("SUPABASE_URL")) { Storage.signReads(viewer, it) }
    }
    response.header(HttpHeaders.CacheControl, "private, no-store")
    respond(status, result)
}

private val imageFields = setOf(
    "imageUrls", "imageUrl", "profileImageUrl", "memorialProfileImageUrl",
    "avatarUrl", "actorAvatarUrl", "authorAvatarUrl",
)

/** 본문이나 닉네임에 다른 사람의 이미지 주소를 넣어도 서명하지 않는다. */
internal fun signImageFields(
    payload: JsonElement,
    base: String,
    sign: (List<String>) -> Map<String, String>,
): JsonElement {
    val prefix = "$base/storage/v1/object/public/${Storage.BUCKET}/"
    val paths = linkedSetOf<String>()
    fun visit(node: JsonElement, image: Boolean, signed: Map<String, String>?): JsonElement = when (node) {
        is JsonObject -> JsonObject(node.mapValues { (key, value) -> visit(value, key in imageFields, signed) })
        is JsonArray -> JsonArray(node.map { visit(it, image, signed) })
        is JsonPrimitive -> if (image && node.isString && node.content.startsWith(prefix)) {
            val path = node.content.removePrefix(prefix)
            val owner = runCatching { UUID.fromString(path.substringBefore('/')) }.getOrNull()
            if (owner != null && isOwnImageUrl(base, owner, node.content)) paths.add(path)
            JsonPrimitive(signed?.get(path).orEmpty())
        } else node
    }
    visit(payload, false, null)
    if (paths.isEmpty()) return payload
    val signed = buildMap { paths.chunked(100).forEach { putAll(sign(it)) } }
    return visit(payload, false, signed)
}
