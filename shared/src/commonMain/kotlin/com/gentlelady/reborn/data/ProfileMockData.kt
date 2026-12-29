package com.gentlelady.reborn.data

import com.gentlelady.reborn.home.domain.model.HomePost
import com.gentlelady.reborn.myprofile.domain.model.MyProfileFeedItem
import reborn.shared.generated.resources.Res
import reborn.shared.generated.resources.img_memorial_bg_dummy
import reborn.shared.generated.resources.img_post_dummy1
import reborn.shared.generated.resources.img_post_dummy2
import reborn.shared.generated.resources.img_post_dummy3
import reborn.shared.generated.resources.img_profile_dummy_1

object ProfileMockData {
    val myProfileUsername = "hong_gild"
    val myProfileDisplayName = "홍길동"
    val myProfileImage = Res.drawable.img_profile_dummy_1
    val myProfileBgImage = Res.drawable.img_memorial_bg_dummy
    val posthumousFeedCount = 5
    val followersCount = 248
    val followingCount = 91

    val myProfileFeeds = listOf(
        MyProfileFeedItem(
            id = "1",
            title = "가을 산책을 하며",
            subtitle = "예전에도 요즘에도 산책하는걸 좋아하는데요 오늘은 북한산으로 산책을 갔답니..",
            thumbnail = Res.drawable.img_post_dummy3,
            likes = 24,
            comments = 6
        ),
        MyProfileFeedItem(
            id = "2",
            title = "요즘 내가 좋아하는 것들",
            subtitle = "여러분들은 어떤 취미를 가지고 계신가요? 저는 최근에 독서와 음악 감상에..",
            thumbnail = Res.drawable.img_post_dummy1,
            likes = 42,
            comments = 11
        ),
        MyProfileFeedItem(
            id = "3",
            title = "세 번째 기록",
            subtitle = "소중한 기억들을 여기에 차곡차곡 남겨둡니다. 나중에 꺼내볼 수 있도록..",
            thumbnail = Res.drawable.img_post_dummy2,
            likes = 15,
            comments = 2
        )
    ).map { item ->
        item.copy(
            post = HomePost(
                id = item.id,
                authorName = myProfileDisplayName,
                authorProfileUrl = myProfileImage,
                contentImageUrl = item.thumbnail,
                caption = item.title + "\n" + item.subtitle,
                likes = item.likes,
                comments = item.comments,
                postedAt = "샘플 게시글",
            )
        )
    }
}
