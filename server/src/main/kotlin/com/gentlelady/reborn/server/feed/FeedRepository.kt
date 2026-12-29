package com.gentlelady.reborn.server.feed

import com.gentlelady.reborn.server.plugins.Db
import com.gentlelady.reborn.server.plugins.getStringList
import java.sql.ResultSet
import java.time.OffsetDateTime
import java.util.UUID

/**
 * 내 프로필 글(posts) + 홈 피드 + 사람↔사람 팔로우/차단.
 * ORM 없이 손으로 쓴 SQL — 추천 랭킹이 SQL 표현식이라 DSL 로 감싸면 오히려 읽기 어렵다.
 */
class FeedRepository {

    /**
     * 팔로우. 성공이면 null, 막히면 에러 코드.
     * - 없는 사람 / 나를 차단한 사람 → user_not_found (차단 사실을 알리지 않는다)
     * - 내가 차단한 사람 → blocked (차단 해제부터)
     * - 비공개 계정 → private_account. ponytail: 팔로우 요청(승인) 기능이 생기기 전까진 막는다
     *   (그냥 받아주면 비공개 글이 바로 보인다). 이미 팔로우 중이면 그대로 성공.
     */
    fun followUser(followerId: UUID, followeeId: UUID, recheck: Boolean = true): String? {
        require(followerId != followeeId) { "cannot follow yourself" }
        val target = Db.queryFirst(
            """
            select p.is_private,
                   exists(select 1 from blocks where blocker_id = p.id and blocked_id = ?) as blocks_me,
                   exists(select 1 from blocks where blocker_id = ? and blocked_id = p.id) as blocked_by_me,
                   exists(select 1 from follows where follower_id = ? and followee_id = p.id) as following
            from profiles p where p.id = ?
            """.trimIndent(),
            followerId, followerId, followerId, followeeId,
        ) { Triple(it.getBoolean("is_private"), it.getBoolean("blocks_me") to it.getBoolean("blocked_by_me"), it.getBoolean("following")) }
            ?: return "user_not_found"
        val (isPrivate, blocks, following) = target
        val error = when {
            blocks.first -> "user_not_found"
            blocks.second -> "blocked"
            following -> null
            isPrivate -> "private_account"
            else -> null
        }
        if (error != null || following) return error
        // 위 검사와 이 저장 사이에 비공개 전환·차단이 끼어들 수 있다 → 저장 문장 안에서 다시 확인 (한 문장 = 원자적)
        val inserted = Db.update(
            """
            insert into follows (follower_id, followee_id)
            select ?, p.id from profiles p
            where p.id = ? and p.is_private = false
              and not exists (
                  select 1 from blocks b
                  where (b.blocker_id = p.id and b.blocked_id = ?) or (b.blocker_id = ? and b.blocked_id = p.id)
              )
            on conflict do nothing
            """.trimIndent(),
            followerId, followeeId, followerId, followerId,
        )
        // 0건 = 그 사이 상태가 바뀜 → 다시 판정해서 알맞은 이유로 (이미 팔로우 중이면 성공)
        return when {
            inserted > 0 -> null
            recheck -> followUser(followerId, followeeId, recheck = false)
            else -> "rejected" // 두 번 연속 상태가 바뀜 — 다시 눌러 달라고
        }
    }

    /** 팔로우 버튼에 그릴 서버 기준 값. */
    fun followState(viewerId: UUID, targetId: UUID): FollowResponse =
        Db.queryFirst(
            """
            select exists(select 1 from follows where follower_id = ? and followee_id = ?) as following,
                   (select count(*) from follows where followee_id = ?) as follower_count
            """.trimIndent(),
            viewerId, targetId, targetId,
        ) { FollowResponse(it.getBoolean("following"), it.getInt("follower_count")) }!!

    fun unfollowUser(followerId: UUID, followeeId: UUID): Int =
        Db.update("delete from follows where follower_id = ? and followee_id = ?", followerId, followeeId)

    fun blockUser(blockerId: UUID, blockedId: UUID): Int {
        require(blockerId != blockedId) { "cannot block yourself" }
        // 차단을 먼저 저장하고 양방향 팔로우를 끊는다. 순서가 반대면 그 사이 들어온 팔로우가 차단과 함께 남는다.
        // ponytail: 트랜잭션 없이 두 문장 — 동시에 시작된 팔로우 저장이 아주 좁은 틈으로 남을 수 있다. 문제 되면 한 트랜잭션으로.
        val inserted = Db.update(
            "insert into blocks (blocker_id, blocked_id) values (?, ?) on conflict do nothing",
            blockerId, blockedId,
        )
        Db.update(
            "delete from follows where (follower_id = ? and followee_id = ?) or (follower_id = ? and followee_id = ?)",
            blockerId, blockedId, blockedId, blockerId,
        )
        return inserted
    }

    fun unblockUser(blockerId: UUID, blockedId: UUID): Int =
        Db.update("delete from blocks where blocker_id = ? and blocked_id = ?", blockerId, blockedId)

    fun listBlocked(blockerId: UUID): List<BlockedUserResponse> =
        Db.query(
            """
            select pr.id, pr.display_name as name, pr.handle, pr.avatar_url
            from blocks b
            join profiles pr on pr.id = b.blocked_id
            where b.blocker_id = ?
            order by b.created_at desc
            """.trimIndent(),
            blockerId,
        ) {
            BlockedUserResponse(
                id = it.getString("id"),
                name = it.getString("name"),
                handle = it.getString("handle"),
                avatarUrl = it.getString("avatar_url"),
            )
        }

    fun createPost(authorId: UUID, req: CreatePostRequest): PostResponse {
        require(req.paragraphs.isEmpty() || (
            req.paragraphs.size == req.imageUrls.size + 1 &&
                req.paragraphs.joinToString("\n").trim() == req.caption
        )) { "사진과 본문 순서가 맞지 않습니다." }
        val publishAt = req.publishAt?.let {
            runCatching { OffsetDateTime.parse(it) }
                .getOrElse { throw IllegalArgumentException("publishAt must be ISO-8601") }
        }
        val afterDays = req.publishAfterDays
        require(publishAt == null || afterDays == null) { "use either publishAt or publishAfterDays" }
        require(afterDays == null || (req.isPosthumous && afterDays in 0..MAX_PUBLISH_AFTER_DAYS)) { "invalid publishAfterDays" }
        // 시점이 빠진 사후 글을 바로 공개해 버리지 않는다
        require(!req.isPosthumous || publishAt != null || afterDays != null) { "posthumous post needs a schedule" }
        val status = if (publishAt != null || afterDays != null) "scheduled" else "published"
        val requestId = req.clientRequestId?.let(UUID::fromString) // 형식 오류 → IllegalArgumentException → 400
        val id = Db.queryFirst(
            """
            insert into posts (author_id, caption, image_urls, paragraphs, is_posthumous, status, publish_at, publish_after_days, client_request_id)
            values (?, ?, ?, ?, ?, ?, ?, ?::int, ?)
            on conflict (author_id, client_request_id) where client_request_id is not null do nothing
            returning id
            """.trimIndent(),
            authorId, req.caption, req.imageUrls.toTypedArray(), req.paragraphs.toTypedArray(), req.isPosthumous, status, publishAt, afterDays, requestId,
        ) { it.getString("id") }
            // 충돌 = 같은 키로 이미 만든 글이 있음 (응답 유실 후 재시도) → 그 글을 돌려준다
            ?: requestId?.let { existingPostId(authorId, it) }
            ?: error("post insert returned nothing")

        return getPost(authorId, UUID.fromString(id)) ?: error("post $id vanished after insert")
    }

    private fun existingPostId(authorId: UUID, clientRequestId: UUID): String? =
        Db.queryFirst(
            "select id from posts where author_id = ? and client_request_id = ?",
            authorId, clientRequestId,
        ) { it.getString("id") }

    /**
     * viewerId 관점의 게시물 한 건 (liked 플래그 포함).
     * 작성자 본인이 아니면: 발행된 글만, 비공개 계정이면 팔로워만, 차단 관계면 안 보인다.
     */
    fun getPost(viewerId: UUID, id: UUID): PostResponse? =
        Db.queryFirst(
            POST_SELECT + " where p.id = ?" + POST_VISIBLE + NOT_BLOCKED,
            viewerId, id, viewerId, viewerId, viewerId, viewerId,
        ) {
            it.toPost("following")
        }

    /**
     * 한 사람의 발행된 글, 최신순 (프로필 화면). 볼 수 없는 사람(비공개·차단)이면 빈 목록 —
     * 예약 글은 본인에게도 안 보인다 (예약 글은 관리 화면에서).
     */
    fun userPosts(viewerId: UUID, authorId: UUID, offset: Int, limit: Int): List<PostResponse> =
        Db.query(
            POST_SELECT + " where p.author_id = ? and p.status = 'published'" + POST_VISIBLE + NOT_BLOCKED + NOT_ARCHIVED + """
            order by p.created_at desc, p.id desc
            offset ? limit ?
            """.trimIndent(),
            viewerId, authorId, viewerId, viewerId, viewerId, viewerId, offset, limit,
        ) { it.toPost("profile") }

    /**
     * 남의 볼 수 있는 게시물 아무거나 (검색 첫 화면). 최근 [RANDOM_POOL]개 안에서만 고른다 —
     * 전체에서 random() 으로 고르면 게시물이 늘수록 매번 다 훑는다. (최근순 색인으로 앞부분만 본다)
     */
    fun randomPosts(viewerId: UUID, limit: Int): List<PostResponse> =
        Db.query(
            "select * from (" + POST_SELECT + " where p.status = 'published' and p.author_id <> ?" + POST_VISIBLE + NOT_BLOCKED + NOT_ARCHIVED + """
            order by p.created_at desc
            limit $RANDOM_POOL
            ) recent
            order by random()
            limit ?
            """.trimIndent(),
            viewerId, viewerId, viewerId, viewerId, viewerId, viewerId, limit,
        ) { it.toPost("search") }

    /** 내가 저장한 게시물 (저장한 순, 지금 볼 수 있는 것만) */
    fun savedPosts(viewerId: UUID, offset: Int, limit: Int): List<PostResponse> =
        Db.query(
            POST_SELECT + """
            join saves s on s.user_id = v.viewer and s.kind = 'post' and s.target_id = p.id
            where true
            """.trimIndent() + POST_VISIBLE + NOT_BLOCKED + """
            order by s.created_at desc
            offset ? limit ?
            """.trimIndent(),
            viewerId, viewerId, viewerId, viewerId, viewerId, offset, limit,
        ) { it.toPost("saved") }

    /** 내 보관함 (보관한 순) */
    fun archivedPosts(viewerId: UUID, offset: Int, limit: Int): List<PostResponse> =
        Db.query(
            POST_SELECT + """
            where p.author_id = v.viewer and p.archived_at is not null
            order by p.archived_at desc
            offset ? limit ?
            """.trimIndent(),
            viewerId, offset, limit,
        ) { it.toPost("archive") }

    /** 내 글 보관/되돌리기. 내 글이 아니면 false */
    fun setArchived(authorId: UUID, postId: UUID, archived: Boolean): Boolean =
        Db.update(
            "update posts set archived_at = case when ? then coalesce(archived_at, now()) end where id = ? and author_id = ?",
            archived, postId, authorId,
        ) == 1

    /** 내 예약 글. "사망 후 N일" 이 먼저, 그다음 날짜순. 아직 발행 전인 것만 */
    fun scheduledPosts(authorId: UUID, offset: Int, limit: Int): List<PostResponse> =
        Db.query(
            POST_SELECT + """
            where p.author_id = v.viewer and p.status = 'scheduled'
            order by p.publish_after_days nulls last, p.publish_at, p.id
            offset ? limit ?
            """.trimIndent(),
            authorId, offset, limit,
        ) { it.toPost("scheduled") }

    /** 예약 글 삭제. 내 글이 아니거나 그 사이 발행됐으면 false — 이미 공개된 글은 지우지 않는다 */
    fun deleteScheduled(authorId: UUID, postId: UUID): Boolean =
        Db.update("delete from posts where id = ? and author_id = ? and status = 'scheduled'", postId, authorId) == 1

    /**
     * 기다리지 않고 바로 공개. 본인이 살아서 올리는 것이므로 사후 글 표시는 뗀다 (생전 글이 된다).
     * 내 글이 아니거나 이미 발행됐으면 false
     */
    fun publishNow(authorId: UUID, postId: UUID): Boolean =
        Db.update(
            "update posts set status = 'published', is_posthumous = false, created_at = now() where id = ? and author_id = ? and status = 'scheduled'",
            postId, authorId,
        ) == 1

    /** 저장/취소. 저장은 지금 볼 수 있는 글만 (못 보면 false) — 둘 다 여러 번 해도 같다 */
    fun setSaved(viewerId: UUID, postId: UUID, saved: Boolean): Boolean {
        if (!saved) {
            Db.update("delete from saves where user_id = ? and kind = 'post' and target_id = ?", viewerId, postId)
            return true
        }
        if (getPost(viewerId, postId) == null) return false
        Db.update("insert into saves (user_id, kind, target_id) values (?, 'post', ?) on conflict do nothing", viewerId, postId)
        return true
    }

    /** 내 글 + 팔로우한 사람들의 최신 게시물. (내 글이 빠지면 방금 올린 글이 홈에 안 보인다) */
    fun followingFeed(viewerId: UUID, limit: Int): List<PostResponse> =
        Db.query(
            POST_SELECT + """
            where p.status = 'published'
              and (p.author_id = ? or p.author_id in (select followee_id from follows where follower_id = ?))
            """.trimIndent() + NOT_BLOCKED + NOT_ARCHIVED + """
            order by p.created_at desc
            limit ?
            """.trimIndent(),
            viewerId, viewerId, viewerId, viewerId, viewerId, limit,
        ) { it.toPost("following") }

    /**
     * 추천: 안 팔로우 + 비공개 아님 + 미차단 + 남의 글. HackerNews 식 시간감쇠 랭킹.
     * ponytail: 결정적 score 정렬(무작위 없음) → offset 페이지네이션이 일관됨.
     */
    fun recommendedFeed(viewerId: UUID, limit: Int): List<PostResponse> =
        Db.query(
            POST_SELECT + """
            where p.status = 'published'
              and pr.is_private = false
              and p.author_id <> ?
              and p.author_id not in (select followee_id from follows where follower_id = ?)
            """.trimIndent() + NOT_BLOCKED + NOT_ARCHIVED + """
            order by (
                ln(1 + p.like_count + p.comment_count * 2)
                - extract(epoch from now() - p.created_at) / 45000.0
            ) desc
            limit ?
            """.trimIndent(),
            viewerId, viewerId, viewerId, viewerId, viewerId, limit,
        ) { it.toPost("recommended") }
}

private const val RANDOM_POOL = 200

/** 100년. V20 의 check 와 같게 */
private const val MAX_PUBLISH_AFTER_DAYS = 36500

/** 첫 `?` = viewerId (liked 서브쿼리). where 절 파라미터는 그 뒤에 온다. */
private const val POST_SELECT = """
    select p.id, p.author_id, pr.display_name as author_name, pr.handle as author_handle,
           pr.avatar_url as author_avatar_url,
           p.caption, p.image_urls, p.paragraphs, p.is_posthumous, p.status, p.publish_at, p.publish_after_days,
           p.like_count, p.comment_count, p.created_at, p.archived_at is not null as archived, p.author_id = v.viewer as mine,
           exists(select 1 from post_likes pl where pl.post_id = p.id and pl.user_id = v.viewer) as liked,
           exists(select 1 from saves sv where sv.user_id = v.viewer and sv.kind = 'post' and sv.target_id = p.id) as saved
    from (select ?::uuid as viewer) v
    cross join posts p
    join profiles pr on pr.id = p.author_id
"""

/** 보관한 글은 목록(피드·프로필·검색)에서 뺀다 — 본인에게도. 보관함에서만 */
private const val NOT_ARCHIVED = " and p.archived_at is null "

/**
 * 보관 안 했고, 본인 글이거나 발행됐고 (공개 계정 또는 내가 팔로우 중). `?` 2개 = viewerId, viewerId.
 * 보관한 글은 본인에게도 없는 글처럼 (상세·댓글·좋아요·저장 목록) — 보관함([archivedPosts])에서만 본다.
 */
private const val POST_VISIBLE = """
    and p.archived_at is null
    and (
        p.author_id = ?
        or (
            p.status = 'published'
            and (
                pr.is_private = false
                or exists(select 1 from follows f where f.follower_id = ? and f.followee_id = p.author_id)
            )
        )
    )
"""

/** 양방향 차단 제외. `?` 2개 = viewerId, viewerId. */
private const val NOT_BLOCKED = """
    and not exists (
        select 1 from blocks b
        where (b.blocker_id = ? and b.blocked_id = p.author_id)
           or (b.blocker_id = p.author_id and b.blocked_id = ?)
    )
"""

private fun ResultSet.toPost(source: String) = PostResponse(
    id = getString("id"),
    authorId = getString("author_id"),
    authorName = getString("author_name"),
    authorHandle = getString("author_handle"),
    authorAvatarUrl = getString("author_avatar_url"),
    caption = getString("caption"),
    imageUrls = getStringList("image_urls"),
    paragraphs = getStringList("paragraphs"),
    isPosthumous = getBoolean("is_posthumous"),
    status = getString("status"),
    likeCount = getInt("like_count"),
    commentCount = getInt("comment_count"),
    saved = getBoolean("saved"),
    archived = getBoolean("archived"),
    mine = getBoolean("mine"),
    liked = getBoolean("liked"),
    createdAt = getObject("created_at", OffsetDateTime::class.java).toString(),
    source = source,
    // 초가 0이어도 "...:00Z" 로 나오게 Instant 로 (OffsetDateTime 은 초를 빼서 앱이 못 읽는다)
    publishAt = getObject("publish_at", OffsetDateTime::class.java)
        ?.takeIf { getString("status") == "scheduled" }?.toInstant()?.toString(),
    publishAfterDays = (getObject("publish_after_days") as Int?)?.takeIf { getString("status") == "scheduled" },
)
