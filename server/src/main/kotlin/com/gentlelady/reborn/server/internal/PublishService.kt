package com.gentlelady.reborn.server.internal

import com.gentlelady.reborn.server.plugins.Db
import kotlinx.serialization.Serializable

@Serializable
data class PublishDueResponse(val published: Int)

/**
 * 예약 게시물 발행: 공개할 때가 된 scheduled 글을 published 로 뒤집는다.
 * 사후 글은 작성자의 사망이 확인되기 전엔(deceased_at null) 날짜가 지나도 공개하지 않는다.
 * created_at 을 발행 시점으로 갱신 → 피드에 새 글로 뜬다.
 */
object PublishService {
    fun publishDue(): Int = Db.update(
        """
        update posts p
        set status = 'published', created_at = now()
        from profiles pr
        where pr.id = p.author_id
          and p.status = 'scheduled'
          and (not p.is_posthumous or pr.deceased_at is not null)
          and coalesce(pr.deceased_at + make_interval(days => p.publish_after_days), p.publish_at) <= now()
        """.trimIndent(),
    )

    /**
     * 사망 확인 기록/취소. 없는 핸들이면 false. 다시 불러도 처음 확인한 시각을 지킨다 (공개일이 밀리지 않게).
     * 취소해도 이미 공개된 글은 되돌리지 않는다.
     */
    fun setDeceased(handle: String, deceased: Boolean): Boolean = Db.update(
        "update profiles set deceased_at = case when ? then coalesce(deceased_at, now()) end where handle = ?",
        deceased, handle,
    ) == 1
}
