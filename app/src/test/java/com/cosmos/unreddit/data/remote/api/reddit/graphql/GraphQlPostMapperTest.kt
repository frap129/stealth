package com.cosmos.unreddit.data.remote.api.reddit.graphql

import com.cosmos.unreddit.data.model.GalleryMedia
import com.cosmos.unreddit.data.model.MediaType
import com.cosmos.unreddit.data.model.PosterType
import com.cosmos.unreddit.data.model.Sort
import com.cosmos.unreddit.data.remote.api.reddit.graphql.mapper.GraphQlPostMapper
import com.cosmos.unreddit.data.remote.api.reddit.graphql.model.GraphQlAwarding
import com.cosmos.unreddit.data.remote.api.reddit.graphql.model.GraphQlAnimatedMedia
import com.cosmos.unreddit.data.remote.api.reddit.graphql.model.GraphQlAuthorInfo
import com.cosmos.unreddit.data.remote.api.reddit.graphql.model.GraphQlContent
import com.cosmos.unreddit.data.remote.api.reddit.graphql.model.GraphQlDimensions
import com.cosmos.unreddit.data.remote.api.reddit.graphql.model.GraphQlFlair
import com.cosmos.unreddit.data.remote.api.reddit.graphql.model.GraphQlGallery
import com.cosmos.unreddit.data.remote.api.reddit.graphql.model.GraphQlGalleryItem
import com.cosmos.unreddit.data.remote.api.reddit.graphql.model.GraphQlGalleryMedia
import com.cosmos.unreddit.data.remote.api.reddit.graphql.model.GraphQlMedia
import com.cosmos.unreddit.data.remote.api.reddit.graphql.model.GraphQlMediaSource
import com.cosmos.unreddit.data.remote.api.reddit.graphql.model.GraphQlPackagedMedia
import com.cosmos.unreddit.data.remote.api.reddit.graphql.model.GraphQlPlaybackMp4s
import com.cosmos.unreddit.data.remote.api.reddit.graphql.model.GraphQlPlaybackPermutation
import com.cosmos.unreddit.data.remote.api.reddit.graphql.model.GraphQlPostNode
import com.cosmos.unreddit.data.remote.api.reddit.graphql.model.GraphQlStreaming
import com.cosmos.unreddit.data.remote.api.reddit.graphql.model.GraphQlStill
import com.cosmos.unreddit.data.remote.api.reddit.graphql.model.GraphQlSubredditRef
import com.cosmos.unreddit.data.remote.api.reddit.graphql.model.PostsByIdsResponse
import com.cosmos.unreddit.util.LinkUtil
import com.cosmos.unreddit.data.remote.api.reddit.model.GalleryData
import com.cosmos.unreddit.data.remote.api.reddit.model.GalleryDataItem
import com.cosmos.unreddit.data.remote.api.reddit.model.GalleryImage
import com.cosmos.unreddit.data.remote.api.reddit.model.GalleryItem
import com.cosmos.unreddit.data.remote.api.reddit.model.ImageSource
import com.cosmos.unreddit.data.remote.api.reddit.model.Media
import com.cosmos.unreddit.data.remote.api.reddit.model.MediaMetadata
import com.cosmos.unreddit.data.remote.api.reddit.model.MediaPreview
import com.cosmos.unreddit.data.remote.api.reddit.model.PostData
import com.cosmos.unreddit.data.remote.api.reddit.model.RedditVideoPreview
import com.squareup.moshi.Moshi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GraphQlPostMapperTest {
    @Test
    fun `maps a self post`() {
        val inputNode: GraphQlPostNode =
            GraphQlPostNode(
                id = "t3_1wzvqsb",
                postTitle = "We are the Android team",
                permalink = "/r/Android/comments/1wzvqsb/we_are/",
                url = "https://www.reddit.com/r/Android/comments/1wzvqsb/we_are/",
                domain = "self.Android",
                createdAt = CREATED_AT,
                score = 144,
                upvoteRatio = 0.92,
                commentCount = 110,
                isSelfPost = true,
                isStickied = true,
                distinguishedAs = "MODERATOR",
                suggestedCommentSort = "NEW",
                content = GraphQlContent(html = "<p>Hello</p>"),
                flair = GraphQlFlair(text = "Discussion"),
                authorFlair = GraphQlFlair(text = "Android team"),
                authorInfo = GraphQlAuthorInfo(name = "android"),
                awardings = listOf(GraphQlAwarding(total = 2), GraphQlAwarding(total = 3)),
                subreddit = GraphQlSubredditRef(name = "Android", prefixedName = "r/Android"),
            )
        val inputMapper: GraphQlPostMapper = GraphQlPostMapper()
        val actualPost: PostData = inputMapper.toPostData(inputNode)
        val actualRatio: Double = requireNotNull(actualPost.ratio)
        val actualIsRedditGallery: Boolean = requireNotNull(actualPost.isRedditGallery)
        assertEquals("t3_1wzvqsb", actualPost.name)
        assertEquals("Android", actualPost.subreddit)
        assertEquals("r/Android", actualPost.prefixedSubreddit)
        assertEquals("/r/Android/comments/1wzvqsb/we_are/", actualPost.permalink)
        assertEquals("We are the Android team", actualPost.title)
        assertEquals(144, actualPost.score)
        assertEquals(110, actualPost.commentsNumber)
        assertTrue(actualPost.isSelf)
        assertEquals("https://www.reddit.com/r/Android/comments/1wzvqsb/we_are/", actualPost.url)
        assertEquals(EXPECTED_CREATED_AT_SECONDS, actualPost.created)
        assertEquals(0.92, actualRatio, 0.0)
        assertEquals(5, actualPost.totalAwards)
        assertEquals("self.Android", actualPost.domain)
        assertEquals("<p>Hello</p>", actualPost.selfTextHtml)
        assertEquals("new", actualPost.suggestedSort)
        assertEquals("moderator", actualPost.distinguished)
        assertEquals(Sort.NEW, Sort.fromName(actualPost.suggestedSort))
        assertEquals(
            PosterType.MODERATOR,
            PosterType.fromDistinguished(actualPost.distinguished),
        )
        assertEquals("Discussion", actualPost.flair)
        assertEquals("Android team", actualPost.authorFlair)
        assertEquals("android", actualPost.author)
        assertTrue(actualPost.isStickied)
        assertFalse(actualPost.isArchived)
        assertFalse(actualPost.isOver18)
        assertFalse(actualPost.isSpoiler)
        assertFalse(actualPost.isLocked)
        assertFalse(actualPost.isOC)
        assertNull(actualPost.hint)
        assertNull(actualPost.crossposts)
        assertNull(actualPost.authorFlairRichText)
        assertTrue(actualPost.linkFlairRichText.isEmpty())
        assertTrue(actualPost.awardings.isEmpty())
        assertNull(actualPost.galleryData)
        assertNull(actualPost.media)
        assertNull(actualPost.mediaPreview)
        assertNull(actualPost.mediaMetadata)
        assertFalse(actualIsRedditGallery)
        assertFalse(actualPost.isVideo)
        assertEquals(MediaType.NO_MEDIA, actualPost.mediaType)
    }

    @Test
    fun `maps an image post preview`() {
        val inputNode: GraphQlPostNode =
            GraphQlPostNode(
                id = "t3_image",
                postTitle = "An image",
                permalink = "/r/Android/comments/image/an_image/",
                url = "https://i.redd.it/image.jpg",
                domain = "i.redd.it",
                createdAt = CREATED_AT,
                media =
                    GraphQlMedia(
                        still = GraphQlStill(source = GraphQlMediaSource("https://i.redd.it/image.jpg", 1200, 800)),
                    ),
            )
        val inputMapper: GraphQlPostMapper = GraphQlPostMapper()
        val actualPost: PostData = inputMapper.toPostData(inputNode)
        val actualPreview: MediaPreview = requireNotNull(actualPost.mediaPreview)
        val actualImageSource: ImageSource = actualPreview.images.single().imageSource
        assertEquals(MediaType.IMAGE, actualPost.mediaType)
        assertFalse(actualPost.isVideo)
        assertNull(actualPost.media)
        assertEquals("https://i.redd.it/image.jpg", actualImageSource.url)
        assertEquals(1200, actualImageSource.width)
        assertEquals(800, actualImageSource.height)
        assertNull(actualPreview.videoPreview)
    }

    @Test
    fun `maps a gallery post`() {
        val inputNode: GraphQlPostNode =
            GraphQlPostNode(
                id = "t3_gallery",
                postTitle = "A gallery",
                permalink = "/r/Android/comments/gallery/a_gallery/",
                url = "https://www.reddit.com/gallery/gallery",
                createdAt = CREATED_AT,
                gallery =
                    GraphQlGallery(
                        items =
                            listOf(
                                GraphQlGalleryItem(
                                    id = "item-id",
                                    mediaId = "media-id",
                                    caption = "First",
                                    url = "https://i.redd.it/first.jpg",
                                    width = 10,
                                    height = 20,
                                ),
                            ),
                    ),
            )
        val inputMapper: GraphQlPostMapper = GraphQlPostMapper()
        val actualPost: PostData = inputMapper.toPostData(inputNode)
        val actualIsRedditGallery: Boolean = requireNotNull(actualPost.isRedditGallery)
        val actualGalleryData: GalleryData = requireNotNull(actualPost.galleryData)
        val actualGalleryItem: GalleryDataItem = actualGalleryData.items.single()
        val actualMetadata: MediaMetadata = requireNotNull(actualPost.mediaMetadata)
        val actualMetadataItem: GalleryItem = actualMetadata.items.single()
        val actualMetadataImage: GalleryImage = requireNotNull(actualMetadataItem.image)
        val actualGalleryUrls: List<String> = actualPost.gallery.map { media: GalleryMedia -> media.url }
        assertTrue(actualIsRedditGallery)
        assertEquals(MediaType.REDDIT_GALLERY, actualPost.mediaType)
        assertFalse(actualPost.isVideo)
        assertEquals("First", actualGalleryItem.caption)
        assertEquals("media-id", actualGalleryItem.mediaId)
        assertEquals("media-id", actualMetadataItem.id)
        assertNull(actualMetadataItem.mimeType)
        assertNull(actualMetadataItem.previews)
        assertEquals("https://i.redd.it/first.jpg", actualMetadataImage.url)
        assertEquals(20, actualMetadataImage.height)
        assertEquals(10, actualMetadataImage.width)
        assertEquals(listOf("https://i.redd.it/first.jpg"), actualGalleryUrls)
        assertTrue(actualGalleryUrls.isNotEmpty())
    }

    @Test
    fun `maps gallery metadata from flat media dimensions`() {
        val inputNode: GraphQlPostNode =
            GraphQlPostNode(
                id = "t3_gallery_flat",
                postTitle = "A flat gallery",
                permalink = "/r/Android/comments/gallery_flat/a_flat_gallery/",
                url = "https://www.reddit.com/gallery/gallery_flat",
                createdAt = CREATED_AT,
                gallery =
                    GraphQlGallery(
                        items =
                            listOf(
                                GraphQlGalleryItem(
                                    caption = "Flat",
                                    media =
                                        GraphQlGalleryMedia(
                                            id = "media-id",
                                            url = "https://i.redd.it/flat.jpg",
                                            width = 10,
                                            height = 20,
                                            dimensions = null,
                                        ),
                                ),
                            ),
                    ),
            )
        val inputMapper: GraphQlPostMapper = GraphQlPostMapper()
        val actualPost: PostData = inputMapper.toPostData(inputNode)
        val actualGalleryItem: GalleryDataItem =
            requireNotNull(actualPost.galleryData).items.single()
        val actualMetadataItem: GalleryItem =
            requireNotNull(actualPost.mediaMetadata).items.single()
        val actualMetadataImage: GalleryImage = requireNotNull(actualMetadataItem.image)
        assertTrue(requireNotNull(actualPost.isRedditGallery))
        assertEquals("Flat", actualGalleryItem.caption)
        assertEquals("media-id", actualGalleryItem.mediaId)
        assertEquals("media-id", actualMetadataItem.id)
        assertEquals("https://i.redd.it/flat.jpg", actualMetadataImage.url)
        assertEquals(10, actualMetadataImage.width)
        assertEquals(20, actualMetadataImage.height)
    }

    @Test
    fun `keeps gallery flag when gallery items lack ids`() {
        val inputNode: GraphQlPostNode =
            GraphQlPostNode(
                id = "t3_gallery",
                postTitle = "A gallery",
                permalink = "/r/Android/comments/gallery/a_gallery/",
                url = "https://www.reddit.com/gallery/gallery",
                createdAt = CREATED_AT,
                gallery = GraphQlGallery(items = listOf(GraphQlGalleryItem(caption = "No ids"))),
            )
        val inputMapper: GraphQlPostMapper = GraphQlPostMapper()
        val actualPost: PostData = inputMapper.toPostData(inputNode)
        val actualIsRedditGallery: Boolean = requireNotNull(actualPost.isRedditGallery)
        val actualGalleryData: GalleryData = requireNotNull(actualPost.galleryData)
        val actualMetadata: MediaMetadata = requireNotNull(actualPost.mediaMetadata)
        assertTrue(actualIsRedditGallery)
        assertTrue(actualGalleryData.items.isEmpty())
        assertTrue(actualMetadata.items.isEmpty())
    }

    @Test
    fun `maps a captured streaming video to a playable reddit video`() {
        val inputJson =
            """
            {"data":{"postsInfoByIds":[{
              "__typename":"SubredditPost",
              "id":"t3_video",
              "postTitle":"A video",
              "permalink":"/r/Android/comments/video/a_video/",
              "url":"https://v.redd.it/x",
              "domain":"v.redd.it",
              "createdAt":"2026-10-07T15:47:48.255000+0000",
              "media":{
                "streaming":{
                  "dashUrl":"https://v.redd.it/x/DASHPlaylist.mpd",
                  "hlsUrl":"https://v.redd.it/x/HLSPlaylist.m3u8",
                  "scrubberMediaUrl":"https://v.redd.it/x/CMAF_96.mp4",
                  "isGif":false,
                  "duration":12,
                  "width":640,
                  "height":360
                }
              }
            }]}}
            """.trimIndent()
        val actualResponse =
            Moshi.Builder()
                .build()
                .adapter(PostsByIdsResponse::class.java)
                .fromJson(inputJson)!!
        val inputNode: GraphQlPostNode =
            requireNotNull(requireNotNull(actualResponse.data?.postsInfoByIds).single())
        val inputMapper: GraphQlPostMapper = GraphQlPostMapper()
        val actualPost: PostData = inputMapper.toPostData(inputNode)
        val actualMedia: Media = requireNotNull(actualPost.media)
        val actualVideo: RedditVideoPreview = requireNotNull(actualMedia.redditVideoPreview)
        assertTrue(actualPost.isVideo)
        assertEquals(MediaType.REDDIT_VIDEO, actualPost.mediaType)
        assertEquals("video", actualMedia.type)
        assertEquals("https://v.redd.it/x/HLSPlaylist.m3u8", actualVideo.fallbackUrl)
        assertEquals(640, actualVideo.width)
        assertEquals(360, actualVideo.height)
        assertEquals(12, actualVideo.duration)
        assertFalse(actualVideo.isGif)
        assertEquals("https://v.redd.it/x/HLSPlaylist.m3u8", actualPost.mediaUrl)
        assertNull(LinkUtil.getRedditSoundTrack(actualPost.mediaUrl))
    }

    @Test
    fun `maps a captured gif stream to a reddit gif`() {
        val inputJson =
            """
            {"data":{"postsInfoByIds":[{
              "__typename":"SubredditPost",
              "id":"t3_gif",
              "postTitle":"A gif",
              "permalink":"/r/Android/comments/gif/a_gif/",
              "url":"https://v.redd.it/gif",
              "domain":"v.redd.it",
              "createdAt":"2026-10-07T15:47:48.255000+0000",
              "media":{
                "streaming":{
                  "scrubberMediaUrl":"https://v.redd.it/gif/CMAF_96.mp4",
                  "isGif":true,
                  "duration":4,
                  "width":320,
                  "height":180
                }
              }
            }]}}
            """.trimIndent()
        val actualResponse =
            Moshi.Builder()
                .build()
                .adapter(PostsByIdsResponse::class.java)
                .fromJson(inputJson)!!
        val inputNode: GraphQlPostNode =
            requireNotNull(requireNotNull(actualResponse.data?.postsInfoByIds).single())
        val inputMapper: GraphQlPostMapper = GraphQlPostMapper()
        val actualPost: PostData = inputMapper.toPostData(inputNode)
        val actualVideo: RedditVideoPreview =
            requireNotNull(requireNotNull(actualPost.media).redditVideoPreview)
        assertTrue(actualPost.isVideo)
        assertEquals(MediaType.REDDIT_GIF, actualPost.mediaType)
        assertTrue(actualVideo.isGif)
        assertEquals("https://v.redd.it/gif/CMAF_96.mp4", actualVideo.fallbackUrl)
        assertEquals("https://v.redd.it/gif/CMAF_96.mp4", actualPost.mediaUrl)
    }

    @Test
    fun `maps a captured i redd it animated gif to a playable reddit gif`() {
        val inputJson =
            """
            {"data":{"postsInfoByIds":[{
              "__typename":"SubredditPost",
              "id":"t3_1giw0we",
              "postTitle":"A gif",
              "permalink":"/r/Android/comments/gif/a_gif/",
              "url":"https://i.redd.it/5apc9mfquqyd1.gif",
              "domain":"i.redd.it",
              "createdAt":"$CREATED_AT",
              "media":{
                "still":{"source":{"dimensions":{"width":640,"height":400},"url":"$STILL_PREVIEW_URL"}},
                "animated":{
                  "gif_source":{"dimensions":{"width":640,"height":400},"url":"$ANIMATED_GIF_URL"},
                  "mp4_source":{"dimensions":{"width":640,"height":400},"url":"$ANIMATED_MP4_URL"}
                }
              }
            }]}}
            """.trimIndent()
        val actualResponse =
            Moshi.Builder()
                .build()
                .adapter(PostsByIdsResponse::class.java)
                .fromJson(inputJson)!!
        val inputNode: GraphQlPostNode =
            requireNotNull(requireNotNull(actualResponse.data?.postsInfoByIds).single())
        val actualPost: PostData = GraphQlPostMapper().toPostData(inputNode)
        val actualVideo: RedditVideoPreview =
            requireNotNull(requireNotNull(actualPost.media).redditVideoPreview)
        assertTrue(actualPost.isVideo)
        assertEquals(MediaType.REDDIT_GIF, actualPost.mediaType)
        assertTrue(actualVideo.isGif)
        assertEquals(ANIMATED_MP4_URL, actualVideo.fallbackUrl)
        assertEquals(actualVideo.fallbackUrl, actualPost.mediaUrl)
        assertEquals(ANIMATED_GIF_URL, actualPost.previewUrl)
        assertEquals(640, actualVideo.width)
        assertEquals(400, actualVideo.height)
    }

    @Test
    fun `falls back to the still preview when the animated gif host is not reddit`() {
        val inputStillUrl: String =
            "https://cf.preview.redd.it/5apc9mfquqyd1.gif?format=png8&s=abc"
        val inputNode: GraphQlPostNode =
            GraphQlPostNode(
                id = "t3_foreign_preview",
                postTitle = "A gif",
                permalink = "/r/Android/comments/gif/a_gif/",
                url = "https://i.redd.it/5apc9mfquqyd1.gif",
                domain = "i.redd.it",
                createdAt = CREATED_AT,
                media =
                    GraphQlMedia(
                        still =
                            GraphQlStill(
                                source =
                                    GraphQlMediaSource(
                                        url = inputStillUrl,
                                        dimensions = GraphQlDimensions(width = 640, height = 400),
                                    ),
                            ),
                        animated =
                            GraphQlAnimatedMedia(
                                gifSource =
                                    GraphQlMediaSource(
                                        url = "https://example.com/a.gif?auto=webp",
                                        dimensions = GraphQlDimensions(width = 640, height = 400),
                                    ),
                            ),
                    ),
            )
        val actualPost: PostData = GraphQlPostMapper().toPostData(inputNode)
        val expectedPreviewUrl: String =
            "https://cf.preview.redd.it/5apc9mfquqyd1.gif?format=png8&s=abc"

        assertEquals(expectedPreviewUrl, actualPost.previewUrl)
    }

    @Test
    fun `rejects an animated mp4 from a foreign host`() {
        val inputNode: GraphQlPostNode =
            GraphQlPostNode(
                id = "t3_foreign_gif",
                postTitle = "A gif",
                permalink = "/r/Android/comments/gif/a_gif/",
                url = "https://i.redd.it/foreign.gif",
                domain = "i.redd.it",
                createdAt = CREATED_AT,
                media =
                    GraphQlMedia(
                        animated =
                            animatedRedditGif("https://example.com/foreign.gif?format=mp4"),
                    ),
            )
        val actualPost: PostData = GraphQlPostMapper().toPostData(inputNode)
        assertNull(actualPost.media)
        assertFalse(actualPost.isVideo)
    }

    @Test
    fun `rejects an animated mp4 without the mp4 format`() {
        val inputNode: GraphQlPostNode =
            GraphQlPostNode(
                id = "t3_not_mp4_gif",
                postTitle = "A gif",
                permalink = "/r/Android/comments/gif/a_gif/",
                url = "https://i.redd.it/not_mp4.gif",
                domain = "i.redd.it",
                createdAt = CREATED_AT,
                media =
                    GraphQlMedia(
                        animated =
                            animatedRedditGif("https://preview.redd.it/not_mp4.gif?format=png8"),
                    ),
            )
        val actualPost: PostData = GraphQlPostMapper().toPostData(inputNode)
        assertNull(actualPost.media)
        assertFalse(actualPost.isVideo)
    }

    @Test
    fun `prefers the streaming scrubber over an animated mp4`() {
        val inputNode: GraphQlPostNode =
            GraphQlPostNode(
                id = "t3_streaming_gif",
                postTitle = "A gif",
                permalink = "/r/Android/comments/gif/a_gif/",
                url = "https://v.redd.it/gif",
                domain = "v.redd.it",
                createdAt = CREATED_AT,
                media =
                    GraphQlMedia(
                        streaming =
                            GraphQlStreaming(
                                scrubberMediaUrl = "https://v.redd.it/gif/CMAF_96.mp4",
                                isGif = true,
                                duration = 4,
                                width = 320,
                                height = 180,
                            ),
                        animated = animatedRedditGif(ANIMATED_MP4_URL),
                    ),
            )
        val actualPost: PostData = GraphQlPostMapper().toPostData(inputNode)
        val actualVideo: RedditVideoPreview =
            requireNotNull(requireNotNull(actualPost.media).redditVideoPreview)
        assertEquals("https://v.redd.it/gif/CMAF_96.mp4", actualVideo.fallbackUrl)
    }

    @Test
    fun `prefers packaged media over an animated mp4`() {
        val inputNode: GraphQlPostNode =
            GraphQlPostNode(
                id = "t3_packaged_gif",
                postTitle = "A gif",
                permalink = "/r/Android/comments/gif/a_gif/",
                url = "https://v.redd.it/gif",
                domain = "v.redd.it",
                createdAt = CREATED_AT,
                media =
                    GraphQlMedia(
                        packagedMedia =
                            GraphQlPackagedMedia(
                                playbackMp4s =
                                    GraphQlPlaybackMp4s(
                                        permutations =
                                            listOf(
                                                GraphQlPlaybackPermutation(
                                                    source =
                                                        GraphQlMediaSource(
                                                            url =
                                                                "https://packaged-media.redd.it/gif/pb/m2-res_480p.mp4?m=DASHPlaylist.mpd",
                                                            width = 480,
                                                            height = 270,
                                                        ),
                                                    bitrateBps = 128000,
                                                ),
                                            ),
                                    ),
                            ),
                        animated = animatedRedditGif(ANIMATED_MP4_URL),
                    ),
            )
        val actualPost: PostData = GraphQlPostMapper().toPostData(inputNode)
        val actualVideo: RedditVideoPreview =
            requireNotNull(requireNotNull(actualPost.media).redditVideoPreview)
        assertEquals(
            "https://packaged-media.redd.it/gif/pb/m2-res_480p.mp4?m=DASHPlaylist.mpd",
            actualVideo.fallbackUrl,
        )
    }

    @Test
    fun `falls back to animated dimensions when streaming dimensions are zero`() {
        val inputNode: GraphQlPostNode =
            GraphQlPostNode(
                id = "t3_dimensionless_gif",
                postTitle = "A gif",
                permalink = "/r/Android/comments/gif/a_gif/",
                url = "https://v.redd.it/gif",
                domain = "v.redd.it",
                createdAt = CREATED_AT,
                media =
                    GraphQlMedia(
                        streaming =
                            GraphQlStreaming(
                                dashUrl = "https://v.redd.it/gif/DASHPlaylist.mpd",
                                isGif = true,
                                duration = 4,
                            ),
                        animated = animatedRedditGif(ANIMATED_MP4_URL),
                    ),
            )
        val actualPost: PostData = GraphQlPostMapper().toPostData(inputNode)
        val actualVideo: RedditVideoPreview =
            requireNotNull(requireNotNull(actualPost.media).redditVideoPreview)
        assertEquals(640, actualVideo.width)
        assertEquals(400, actualVideo.height)
    }

    @Test
    fun `prefers packaged playback mp4 when the scrubber url is absent`() {
        val inputNode: GraphQlPostNode =
            GraphQlPostNode(
                id = "t3_video",
                postTitle = "A video",
                permalink = "/r/Android/comments/video/a_video/",
                url = "https://v.redd.it/video",
                domain = "v.redd.it",
                createdAt = CREATED_AT,
                media =
                    GraphQlMedia(
                        streaming =
                            GraphQlStreaming(
                                dashUrl = "https://v.redd.it/video/DASHPlaylist.mpd",
                                duration = 12,
                                width = 640,
                                height = 360,
                            ),
                        packagedMedia =
                            GraphQlPackagedMedia(
                                playbackMp4s =
                                    GraphQlPlaybackMp4s(
                                        permutations =
                                            listOf(
                                                GraphQlPlaybackPermutation(
                                                    source =
                                                        GraphQlMediaSource(
                                                            "https://v.redd.it/video/CMAF_128.mp4",
                                                        ),
                                                    bitrateBps = 128000,
                                                ),
                                            ),
                                    ),
                            ),
                    ),
            )
        val inputMapper: GraphQlPostMapper = GraphQlPostMapper()
        val actualPost: PostData = inputMapper.toPostData(inputNode)
        val actualVideo: RedditVideoPreview =
            requireNotNull(requireNotNull(actualPost.media).redditVideoPreview)
        assertTrue(actualPost.isVideo)
        assertEquals(MediaType.REDDIT_VIDEO, actualPost.mediaType)
        assertEquals("https://v.redd.it/video/CMAF_128.mp4", actualVideo.fallbackUrl)
        assertEquals("https://v.redd.it/video/CMAF_128.mp4", actualPost.mediaUrl)
        assertEquals(
            "https://v.redd.it/video/CMAF_AUDIO_128.mp4",
            LinkUtil.getRedditSoundTrack(actualPost.mediaUrl),
        )
    }

    @Test
    fun `prefers highest resolution packaged media mp4 from a wire response`() {
        val inputJson =
            """
            {"data":{"postsInfoByIds":[{
              "__typename":"SubredditPost",
              "id":"t3_video",
              "postTitle":"A video",
              "permalink":"/r/Android/comments/video/a_video/",
              "url":"https://v.redd.it/video",
              "domain":"v.redd.it",
              "createdAt":"$CREATED_AT",
              "media":{
                "streaming":{
                  "scrubberMediaUrl":"https://v.redd.it/video/CMAF_96.mp4",
                  "duration":12,
                  "width":640,
                  "height":360
                },
                "packagedMedia":{
                  "playbackMp4s":{
                    "permutations":[
                      {"source":{"url":"https://packaged-media.redd.it/video/pb/m2-res_220p.mp4?m=DASHPlaylist.mpd","width":220,"height":124}},
                      {"source":{"url":"https://packaged-media.redd.it/video/pb/m2-res_480p.mp4?m=DASHPlaylist.mpd","width":480,"height":270}}
                    ]
                  }
                }
              }
            }]}}
            """.trimIndent()
        val actualResponse =
            Moshi.Builder()
                .build()
                .adapter(PostsByIdsResponse::class.java)
                .fromJson(inputJson)!!
        val actualNode: GraphQlPostNode =
            requireNotNull(requireNotNull(actualResponse.data?.postsInfoByIds).single())
        val actualPost: PostData = GraphQlPostMapper().toPostData(actualNode)
        val actualVideo: RedditVideoPreview =
            requireNotNull(requireNotNull(actualPost.media).redditVideoPreview)

        assertEquals(MediaType.REDDIT_VIDEO, actualPost.mediaType)
        assertEquals(
            "https://packaged-media.redd.it/video/pb/m2-res_480p.mp4?m=DASHPlaylist.mpd",
            actualVideo.fallbackUrl,
        )
        assertNull(LinkUtil.getRedditSoundTrack(actualPost.mediaUrl))
    }

    @Test
    fun `prefers hls manifest when packaged mp4 has lower resolution than source`() {
        val inputJson: String =
            """
            {"data":{"postsInfoByIds":[{
              "__typename":"SubredditPost",
              "id":"t3_1y5w5tw",
              "postTitle":"Brazil's Christ the Redeemer appears to float above the clouds",
              "permalink":"/r/interestingasfuck/comments/1y5w5tw/brazils_christ_the_redeemer_appears_to_float/",
              "url":"https://v.redd.it/8yf4auqn4x3i1",
              "domain":"v.redd.it",
              "createdAt":"2026-11-26T08:34:13.534000+0000",
              "media":{
                "streaming":{
                  "__typename":"StreamingMedia",
                  "dashUrl":"https://v.redd.it/8yf4auqn4x3i1/DASHPlaylist.mpd?f=hd%2CsubsAll%2ChlsSpecOrder%2Cvp9&v=1&a=1798301895%2CYzBkYmQwZDlmMGZmODI1ZGQxZDVmY2I1NDkyODFiZDNlY2E3MmJkMDFhYWJhMWYyZDQ5YTE4OTExMTEwZjIzZA%3D%3D",
                  "dimensions":{"height":1920,"width":1080},
                  "duration":24,
                  "hlsUrl":"https://v.redd.it/8yf4auqn4x3i1/HLSPlaylist.m3u8?f=hd%2CsubsAll%2ChlsSpecOrder%2Cvp9&v=1&a=1798301895%2CYzI2NmE5MjJhZjk1MWZlYTFkZWZjOTc1NzgyNGJkMzJkYzc3MjI4ZTY1NThiNTRjZWYxNzFkZWVmYjVjY2U4Nw%3D%3D",
                  "isGif":false,
                  "scrubberMediaUrl":"https://v.redd.it/8yf4auqn4x3i1/CMAF_96.mp4"
                },
                "packagedMedia":{
                  "__typename":"PackagedMedia",
                  "playbackMp4s":{
                    "duration":24,
                    "permutations":[
                      {"source":{"bitrateBps":1053544,"dimensions":{"height":854,"width":480},"url":"https://packaged-media.redd.it/8yf4auqn4x3i1/pb/m2-res_854p.mp4?m=DASHPlaylist.mpd&c=wh_ben_en&var=sgpssan&v=1&e=1795726800&s=4e78a58a115c3a4952cf1ca642f9966b4c48e31f","videoCodec":"H264"}},
                      {"source":{"bitrateBps":1903396,"dimensions":{"height":1280,"width":720},"url":"https://packaged-media.redd.it/8yf4auqn4x3i1/pb/m2-res_1280p.mp4?m=DASHPlaylist.mpd&c=wh_ben_en&var=sgpssan&v=1&e=1795726800&s=12e3b9395476aaccd840126e7eea625f1d2ce96d","videoCodec":"H264"}}
                    ]
                  }
                }
              }
            }]}}
            """.trimIndent()
        val inputResponse: PostsByIdsResponse =
            requireNotNull(
                Moshi.Builder()
                    .build()
                    .adapter(PostsByIdsResponse::class.java)
                    .fromJson(inputJson),
            )
        val inputNode: GraphQlPostNode =
            requireNotNull(requireNotNull(inputResponse.data?.postsInfoByIds).single())
        val inputMapper: GraphQlPostMapper = GraphQlPostMapper()

        val actualPost: PostData = inputMapper.toPostData(inputNode)
        val actualVideo: RedditVideoPreview =
            requireNotNull(requireNotNull(actualPost.media).redditVideoPreview)
        val expectedHlsUrl: String =
            "https://v.redd.it/8yf4auqn4x3i1/HLSPlaylist.m3u8?f=hd%2CsubsAll%2ChlsSpecOrder%2Cvp9&v=1&a=1798301895%2CYzI2NmE5MjJhZjk1MWZlYTFkZWZjOTc1NzgyNGJkMzJkYzc3MjI4ZTY1NThiNTRjZWYxNzFkZWVmYjVjY2U4Nw%3D%3D"

        assertEquals(expectedHlsUrl, actualVideo.fallbackUrl)
        assertEquals(expectedHlsUrl, actualPost.mediaUrl)
    }

    @Test
    fun `prefers hls manifest when packaged mp4 has lower resolution and dash is absent`() {
        val inputHlsUrl: String = "https://v.redd.it/video/HLSPlaylist.m3u8"
        val inputPackagedUrl: String =
            "https://packaged-media.redd.it/video/pb/m2-res_720p.mp4?m=DASHPlaylist.mpd"
        val inputNode: GraphQlPostNode =
            GraphQlPostNode(
                id = "t3_video",
                postTitle = "A video",
                permalink = "/r/Android/comments/video/a_video/",
                url = "https://v.redd.it/video",
                domain = "v.redd.it",
                createdAt = CREATED_AT,
                media =
                    GraphQlMedia(
                        streaming =
                            GraphQlStreaming(
                                hlsUrl = inputHlsUrl,
                                dimensions = GraphQlDimensions(width = 1080, height = 1920),
                            ),
                        packagedMedia =
                            GraphQlPackagedMedia(
                                playbackMp4s =
                                    GraphQlPlaybackMp4s(
                                        permutations =
                                            listOf(
                                                GraphQlPlaybackPermutation(
                                                    source =
                                                        GraphQlMediaSource(
                                                            url = inputPackagedUrl,
                                                            dimensions =
                                                                GraphQlDimensions(
                                                                    width = 720,
                                                                    height = 1280,
                                                                ),
                                                        ),
                                                ),
                                            ),
                                    ),
                            ),
                    ),
            )
        val inputMapper: GraphQlPostMapper = GraphQlPostMapper()

        val actualPost: PostData = inputMapper.toPostData(inputNode)
        val actualVideo: RedditVideoPreview =
            requireNotNull(requireNotNull(actualPost.media).redditVideoPreview)
        val expectedHlsUrl: String = "https://v.redd.it/video/HLSPlaylist.m3u8"

        assertEquals(expectedHlsUrl, actualVideo.fallbackUrl)
    }

    @Test
    fun `prefers packaged mp4 when its resolution matches the source`() {
        val inputDashUrl: String = "https://v.redd.it/video/DASHPlaylist.mpd"
        val inputPackagedUrl: String =
            "https://packaged-media.redd.it/video/pb/m2-res_720p.mp4?m=DASHPlaylist.mpd"
        val inputNode: GraphQlPostNode =
            GraphQlPostNode(
                id = "t3_video",
                postTitle = "A video",
                permalink = "/r/Android/comments/video/a_video/",
                url = "https://v.redd.it/video",
                domain = "v.redd.it",
                createdAt = CREATED_AT,
                media =
                    GraphQlMedia(
                        streaming =
                            GraphQlStreaming(
                                dashUrl = inputDashUrl,
                                dimensions = GraphQlDimensions(width = 1280, height = 720),
                            ),
                        packagedMedia =
                            GraphQlPackagedMedia(
                                playbackMp4s =
                                    GraphQlPlaybackMp4s(
                                        permutations =
                                            listOf(
                                                GraphQlPlaybackPermutation(
                                                    source =
                                                        GraphQlMediaSource(
                                                            url = inputPackagedUrl,
                                                            dimensions =
                                                                GraphQlDimensions(
                                                                    width = 1280,
                                                                    height = 720,
                                                                ),
                                                        ),
                                                ),
                                            ),
                                    ),
                            ),
                    ),
            )
        val inputMapper: GraphQlPostMapper = GraphQlPostMapper()

        val actualPost: PostData = inputMapper.toPostData(inputNode)
        val actualVideo: RedditVideoPreview =
            requireNotNull(requireNotNull(actualPost.media).redditVideoPreview)
        val expectedPackagedUrl: String =
            "https://packaged-media.redd.it/video/pb/m2-res_720p.mp4?m=DASHPlaylist.mpd"

        assertEquals(expectedPackagedUrl, actualVideo.fallbackUrl)
    }

    @Test
    fun `prefers packaged mp4 when source dimensions are missing`() {
        val inputDashUrl: String = "https://v.redd.it/video/DASHPlaylist.mpd"
        val inputPackagedUrl: String =
            "https://packaged-media.redd.it/video/pb/m2-res_720p.mp4?m=DASHPlaylist.mpd"
        val inputNode: GraphQlPostNode =
            GraphQlPostNode(
                id = "t3_video",
                postTitle = "A video",
                permalink = "/r/Android/comments/video/a_video/",
                url = "https://v.redd.it/video",
                domain = "v.redd.it",
                createdAt = CREATED_AT,
                media =
                    GraphQlMedia(
                        streaming = GraphQlStreaming(dashUrl = inputDashUrl),
                        packagedMedia =
                            GraphQlPackagedMedia(
                                playbackMp4s =
                                    GraphQlPlaybackMp4s(
                                        permutations =
                                            listOf(
                                                GraphQlPlaybackPermutation(
                                                    source =
                                                        GraphQlMediaSource(
                                                            url = inputPackagedUrl,
                                                            dimensions =
                                                                GraphQlDimensions(
                                                                    width = 1280,
                                                                    height = 720,
                                                                ),
                                                        ),
                                                ),
                                            ),
                                    ),
                            ),
                    ),
            )
        val inputMapper: GraphQlPostMapper = GraphQlPostMapper()

        val actualPost: PostData = inputMapper.toPostData(inputNode)
        val actualVideo: RedditVideoPreview =
            requireNotNull(requireNotNull(actualPost.media).redditVideoPreview)
        val expectedPackagedUrl: String =
            "https://packaged-media.redd.it/video/pb/m2-res_720p.mp4?m=DASHPlaylist.mpd"

        assertEquals(expectedPackagedUrl, actualVideo.fallbackUrl)
    }

    @Test
    fun `prefers packaged mp4 when source dimensions are non-positive`() {
        val inputDashUrl: String = "https://v.redd.it/video/DASHPlaylist.mpd"
        val inputPackagedUrl: String =
            "https://packaged-media.redd.it/video/pb/m2-res_720p.mp4?m=DASHPlaylist.mpd"
        val inputNode: GraphQlPostNode =
            GraphQlPostNode(
                id = "t3_video",
                postTitle = "A video",
                permalink = "/r/Android/comments/video/a_video/",
                url = "https://v.redd.it/video",
                domain = "v.redd.it",
                createdAt = CREATED_AT,
                media =
                    GraphQlMedia(
                        streaming =
                            GraphQlStreaming(
                                dashUrl = inputDashUrl,
                                dimensions = GraphQlDimensions(width = -1080, height = -1920),
                            ),
                        packagedMedia =
                            GraphQlPackagedMedia(
                                playbackMp4s =
                                    GraphQlPlaybackMp4s(
                                        permutations =
                                            listOf(
                                                GraphQlPlaybackPermutation(
                                                    source =
                                                        GraphQlMediaSource(
                                                            url = inputPackagedUrl,
                                                            dimensions =
                                                                GraphQlDimensions(
                                                                    width = 720,
                                                                    height = 1280,
                                                                ),
                                                        ),
                                                ),
                                            ),
                                    ),
                            ),
                    ),
            )
        val inputMapper: GraphQlPostMapper = GraphQlPostMapper()

        val actualPost: PostData = inputMapper.toPostData(inputNode)
        val actualVideo: RedditVideoPreview =
            requireNotNull(requireNotNull(actualPost.media).redditVideoPreview)
        val expectedPackagedUrl: String =
            "https://packaged-media.redd.it/video/pb/m2-res_720p.mp4?m=DASHPlaylist.mpd"

        assertEquals(expectedPackagedUrl, actualVideo.fallbackUrl)
    }

    @Test
    fun `prefers packaged mp4 when packaged dimensions are non-positive`() {
        val inputDashUrl: String = "https://v.redd.it/video/DASHPlaylist.mpd"
        val inputPackagedUrl: String =
            "https://packaged-media.redd.it/video/pb/m2-res_720p.mp4?m=DASHPlaylist.mpd"
        val inputNode: GraphQlPostNode =
            GraphQlPostNode(
                id = "t3_video",
                postTitle = "A video",
                permalink = "/r/Android/comments/video/a_video/",
                url = "https://v.redd.it/video",
                domain = "v.redd.it",
                createdAt = CREATED_AT,
                media =
                    GraphQlMedia(
                        streaming =
                            GraphQlStreaming(
                                dashUrl = inputDashUrl,
                                dimensions = GraphQlDimensions(width = 1080, height = 1920),
                            ),
                        packagedMedia =
                            GraphQlPackagedMedia(
                                playbackMp4s =
                                    GraphQlPlaybackMp4s(
                                        permutations =
                                            listOf(
                                                GraphQlPlaybackPermutation(
                                                    source =
                                                        GraphQlMediaSource(
                                                            url = inputPackagedUrl,
                                                            dimensions =
                                                                GraphQlDimensions(
                                                                    width = -720,
                                                                    height = -1280,
                                                                ),
                                                        ),
                                                ),
                                            ),
                                    ),
                            ),
                    ),
            )
        val inputMapper: GraphQlPostMapper = GraphQlPostMapper()

        val actualPost: PostData = inputMapper.toPostData(inputNode)
        val actualVideo: RedditVideoPreview =
            requireNotNull(requireNotNull(actualPost.media).redditVideoPreview)
        val expectedPackagedUrl: String =
            "https://packaged-media.redd.it/video/pb/m2-res_720p.mp4?m=DASHPlaylist.mpd"

        assertEquals(expectedPackagedUrl, actualVideo.fallbackUrl)
    }

    @Test
    fun `prefers packaged mp4 when no higher resolution manifest is available`() {
        val inputPackagedUrl: String =
            "https://packaged-media.redd.it/video/pb/m2-res_720p.mp4?m=DASHPlaylist.mpd"
        val inputNode: GraphQlPostNode =
            GraphQlPostNode(
                id = "t3_video",
                postTitle = "A video",
                permalink = "/r/Android/comments/video/a_video/",
                url = "https://v.redd.it/video",
                domain = "v.redd.it",
                createdAt = CREATED_AT,
                media =
                    GraphQlMedia(
                        streaming =
                            GraphQlStreaming(
                                dimensions = GraphQlDimensions(width = 1080, height = 1920),
                            ),
                        packagedMedia =
                            GraphQlPackagedMedia(
                                playbackMp4s =
                                    GraphQlPlaybackMp4s(
                                        permutations =
                                            listOf(
                                                GraphQlPlaybackPermutation(
                                                    source =
                                                        GraphQlMediaSource(
                                                            url = inputPackagedUrl,
                                                            dimensions =
                                                                GraphQlDimensions(
                                                                    width = 720,
                                                                    height = 1280,
                                                                ),
                                                        ),
                                                ),
                                            ),
                                    ),
                            ),
                    ),
            )
        val inputMapper: GraphQlPostMapper = GraphQlPostMapper()

        val actualPost: PostData = inputMapper.toPostData(inputNode)
        val actualVideo: RedditVideoPreview =
            requireNotNull(requireNotNull(actualPost.media).redditVideoPreview)
        val expectedPackagedUrl: String =
            "https://packaged-media.redd.it/video/pb/m2-res_720p.mp4?m=DASHPlaylist.mpd"

        assertEquals(expectedPackagedUrl, actualVideo.fallbackUrl)
    }

    @Test
    fun `maps packaged reddit gif from a wire response`() {
        val inputJson =
            """
            {"data":{"postsInfoByIds":[{
              "__typename":"SubredditPost",
              "id":"t3_gif",
              "postTitle":"A gif",
              "permalink":"/r/Android/comments/gif/a_gif/",
              "url":"https://v.redd.it/gif",
              "domain":"v.redd.it",
              "createdAt":"$CREATED_AT",
              "media":{
                "streaming":{
                  "scrubberMediaUrl":"https://v.redd.it/gif/CMAF_96.mp4",
                  "isGif":true,
                  "duration":4,
                  "width":320,
                  "height":180
                },
                "packagedMedia":{
                  "playbackMp4s":{
                    "permutations":[
                      {"source":{"url":"https://packaged-media.redd.it/gif/pb/m2-vp9-res_360p.mp4?m=DASHPlaylist.mpd","width":640,"height":360}}
                    ]
                  }
                }
              }
            }]}}
            """.trimIndent()
        val actualResponse =
            Moshi.Builder()
                .build()
                .adapter(PostsByIdsResponse::class.java)
                .fromJson(inputJson)!!
        val actualNode: GraphQlPostNode =
            requireNotNull(requireNotNull(actualResponse.data?.postsInfoByIds).single())
        val actualPost: PostData = GraphQlPostMapper().toPostData(actualNode)
        val actualVideo: RedditVideoPreview =
            requireNotNull(requireNotNull(actualPost.media).redditVideoPreview)

        assertEquals(MediaType.REDDIT_GIF, actualPost.mediaType)
        assertTrue(actualVideo.isGif)
        assertEquals(
            "https://packaged-media.redd.it/gif/pb/m2-vp9-res_360p.mp4?m=DASHPlaylist.mpd",
            actualPost.mediaUrl,
        )
    }

    @Test
    fun `falls back to hls manifest without packaged media`() {
        val inputNode: GraphQlPostNode =
            GraphQlPostNode(
                id = "t3_video",
                postTitle = "A video",
                permalink = "/r/Android/comments/video/a_video/",
                url = "https://v.redd.it/video",
                domain = "v.redd.it",
                createdAt = CREATED_AT,
                media =
                    GraphQlMedia(
                        streaming =
                            GraphQlStreaming(
                                dashUrl = "https://v.redd.it/video/DASHPlaylist.mpd",
                                hlsUrl = "https://v.redd.it/video/HLSPlaylist.m3u8",
                                duration = 8,
                            ),
                        packagedMedia =
                            GraphQlPackagedMedia(
                                playbackMp4s =
                                    GraphQlPlaybackMp4s(
                                        permutations =
                                            listOf(
                                                GraphQlPlaybackPermutation(
                                                    source =
                                                        GraphQlMediaSource(
                                                            "https://v.redd.it/video/HLSPlaylist.m3u8",
                                                        ),
                                                ),
                                            ),
                                    ),
                            ),
                    ),
            )
        val inputMapper: GraphQlPostMapper = GraphQlPostMapper()
        val actualPost: PostData = inputMapper.toPostData(inputNode)
        val actualVideo: RedditVideoPreview =
            requireNotNull(requireNotNull(actualPost.media).redditVideoPreview)

        assertTrue(actualPost.isVideo)
        assertEquals(MediaType.REDDIT_VIDEO, actualPost.mediaType)
        assertEquals("https://v.redd.it/video/HLSPlaylist.m3u8", actualVideo.fallbackUrl)
        assertNull(LinkUtil.getRedditSoundTrack(actualPost.mediaUrl))
    }

    @Test
    fun `prefers reddit cdn hls manifest over scrubber`() {
        val inputHlsUrl: String =
            "https://cf.v.redd.it/video/HLSPlaylist.m3u8?f=hd&a=token"
        val inputScrubberUrl: String = "https://v.redd.it/video/CMAF_96.mp4"
        val inputNode: GraphQlPostNode =
            GraphQlPostNode(
                id = "t3_video",
                postTitle = "A video",
                permalink = "/r/Android/comments/video/a_video/",
                url = "https://v.redd.it/video",
                domain = "v.redd.it",
                createdAt = CREATED_AT,
                media =
                    GraphQlMedia(
                        streaming =
                            GraphQlStreaming(
                                hlsUrl = inputHlsUrl,
                                scrubberMediaUrl = inputScrubberUrl,
                                dimensions = GraphQlDimensions(width = 1080, height = 1920),
                            ),
                    ),
            )
        val actualPost: PostData = GraphQlPostMapper().toPostData(inputNode)
        val actualVideo: RedditVideoPreview =
            requireNotNull(requireNotNull(actualPost.media).redditVideoPreview)

        assertEquals(inputHlsUrl, actualVideo.fallbackUrl)
    }

    @Test
    fun `falls back to dash when hls is unusable`() {
        val inputDashUrl: String = "https://v.redd.it/video/DASHPlaylist.mpd?f=hd"
        val inputHlsUrls: List<String?> =
            listOf(
                null,
                "",
                "not-a-url",
                "https://v.redd.it/video/HLSPlaylist.mp4",
                "https://example.com/video/HLSPlaylist.m3u8",
            )

        inputHlsUrls.forEach { inputHlsUrl: String? ->
            val inputNode: GraphQlPostNode =
                GraphQlPostNode(
                    id = "t3_video",
                    postTitle = "A video",
                    permalink = "/r/Android/comments/video/a_video/",
                    url = "https://v.redd.it/video",
                    domain = "v.redd.it",
                    createdAt = CREATED_AT,
                    media =
                        GraphQlMedia(
                            streaming =
                                GraphQlStreaming(
                                    dashUrl = inputDashUrl,
                                    hlsUrl = inputHlsUrl,
                                ),
                        ),
                )
            val actualPost: PostData = GraphQlPostMapper().toPostData(inputNode)
            val actualVideo: RedditVideoPreview =
                requireNotNull(requireNotNull(actualPost.media).redditVideoPreview)

            assertEquals(inputDashUrl, actualVideo.fallbackUrl)
        }
    }

    @Test
    fun `does not map a youtube video embed to a reddit video`() {
        val inputNode: GraphQlPostNode =
            GraphQlPostNode(
                id = "t3_youtube",
                postTitle = "A youtube video",
                permalink = "/r/Android/comments/youtube/a_youtube_video/",
                url = "https://www.youtube.com/watch?v=abc",
                domain = "youtube.com",
                createdAt = CREATED_AT,
                media =
                    GraphQlMedia(
                        video =
                            GraphQlStreaming(
                                dashUrl = "https://www.youtube.com/dash.mpd",
                                hlsUrl = "https://www.youtube.com/hls.m3u8",
                                duration = 8,
                            ),
                    ),
            )
        val inputMapper: GraphQlPostMapper = GraphQlPostMapper()
        val actualPost: PostData = inputMapper.toPostData(inputNode)
        assertNull(actualPost.media)
        assertFalse(actualPost.isVideo)
        assertEquals(MediaType.LINK, actualPost.mediaType)
    }

    @Test
    fun `routes a redgifs post re-hosted by reddit to the redgifs source`() {
        val inputNode: GraphQlPostNode =
            rehostedThirdPartyNode(
                url = "https://www.redgifs.com/watch/defenselessspitefulatlanticspadefish",
                domain = "redgifs.com",
            )
        val actualPost: PostData = GraphQlPostMapper().toPostData(inputNode)
        assertEquals(MediaType.REDGIFS, actualPost.mediaType)
        assertEquals(inputNode.url, actualPost.mediaUrl)
    }

    @Test
    fun `routes other third-party posts re-hosted by reddit to their own sources`() {
        val inputCases: List<Triple<String, String, MediaType>> =
            listOf(
                Triple("https://gfycat.com/abc", "gfycat.com", MediaType.GFYCAT),
                Triple("https://streamable.com/abc", "streamable.com", MediaType.STREAMABLE),
                Triple("https://i.imgur.com/abc.gifv", "i.imgur.com", MediaType.IMGUR_GIF),
                Triple("https://i.imgur.com/abc.mp4", "i.imgur.com", MediaType.IMGUR_VIDEO),
                Triple("https://imgur.com/a/abc", "imgur.com", MediaType.IMGUR_ALBUM),
            )
        for ((inputUrl: String, inputDomain: String, expectedType: MediaType) in inputCases) {
            val inputNode: GraphQlPostNode = rehostedThirdPartyNode(inputUrl, inputDomain)
            val actualPost: PostData = GraphQlPostMapper().toPostData(inputNode)
            assertEquals(inputDomain, expectedType, actualPost.mediaType)
            assertEquals(inputDomain, inputUrl, actualPost.mediaUrl)
        }
    }

    private fun rehostedThirdPartyNode(url: String, domain: String): GraphQlPostNode =
        GraphQlPostNode(
            id = "t3_1ycqv0m",
            postTitle = "Re-hosted",
            permalink = "/r/videos/comments/1ycqv0m/rehosted/",
            url = url,
            domain = domain,
            createdAt = CREATED_AT,
            media =
                GraphQlMedia(
                    streaming =
                        GraphQlStreaming(
                            dashUrl = "https://v.redd.it/wah41td29k5i1/DASHPlaylist.mpd?v=1",
                            hlsUrl = "https://v.redd.it/wah41td29k5i1/HLSPlaylist.m3u8?v=1",
                            scrubberMediaUrl = "https://v.redd.it/wah41td29k5i1/CMAF_96.mp4",
                            duration = 14,
                            isGif = true,
                        ),
                ),
        )

    @Test
    fun `parses a zulu timestamp with a short fraction`() {
        val inputNode: GraphQlPostNode =
            GraphQlPostNode(
                id = "t3_zulu",
                postTitle = "Zulu",
                permalink = "/r/Android/comments/zulu/zulu/",
                url = "https://www.reddit.com/r/Android/comments/zulu/zulu/",
                createdAt = "2026-10-07T15:47:48.2Z",
            )
        val inputMapper: GraphQlPostMapper = GraphQlPostMapper()
        val actualPost: PostData = inputMapper.toPostData(inputNode)
        assertEquals(EXPECTED_CREATED_AT_SECONDS, actualPost.created)
    }

    @Test
    fun `parses an ISO offset timestamp`() {
        val inputNode: GraphQlPostNode =
            GraphQlPostNode(
                id = "t3_offset",
                postTitle = "Offset",
                permalink = "/r/Android/comments/offset/offset/",
                url = "https://www.reddit.com/r/Android/comments/offset/offset/",
                createdAt = "2026-10-07T17:47:48.255000+02:00",
            )
        val inputMapper: GraphQlPostMapper = GraphQlPostMapper()
        val actualPost: PostData = inputMapper.toPostData(inputNode)
        assertEquals(EXPECTED_CREATED_AT_SECONDS, actualPost.created)
    }

    @Test
    fun `falls back to epoch zero for a malformed timestamp`() {
        val inputNode: GraphQlPostNode =
            GraphQlPostNode(
                id = "t3_malformed",
                postTitle = "Malformed",
                permalink = "/r/Android/comments/malformed/malformed/",
                url = "https://www.reddit.com/r/Android/comments/malformed/malformed/",
                createdAt = "not-a-timestamp",
            )
        val inputMapper: GraphQlPostMapper = GraphQlPostMapper()
        val actualPost: PostData = inputMapper.toPostData(inputNode)
        assertEquals(INVALID_EPOCH_SECONDS, actualPost.created)
    }

    @Test
    fun `maps a missing subreddit and author to safe defaults`() {
        val inputNode: GraphQlPostNode =
            GraphQlPostNode(
                id = "t3_missing",
                postTitle = "Missing metadata",
                permalink = "/r/comments/missing/missing_metadata/",
                url = "https://example.com/missing",
                createdAt = CREATED_AT,
                subreddit = null,
                authorInfo = null,
                domain = null,
            )
        val inputMapper: GraphQlPostMapper = GraphQlPostMapper()
        val actualPost: PostData = inputMapper.toPostData(inputNode)
        assertEquals("", actualPost.subreddit)
        assertEquals("r/", actualPost.prefixedSubreddit)
        assertEquals("", actualPost.author)
        assertEquals("", actualPost.domain)
    }

    @Test
    fun `maps a post node with missing fields to safe defaults`() {
        val inputNode: GraphQlPostNode = GraphQlPostNode(typename = "DeletedSubredditPost")
        val inputMapper: GraphQlPostMapper = GraphQlPostMapper()
        val actualPost: PostData = inputMapper.toPostData(inputNode)
        assertEquals("", actualPost.name)
        assertEquals("", actualPost.title)
        assertEquals("", actualPost.permalink)
        assertEquals("", actualPost.url)
        assertEquals(INVALID_EPOCH_SECONDS, actualPost.created)
    }

    @Test
    fun `maps nested media and gallery dimensions from JSON`() {
        val inputJson =
            """
            {"data":{"postsInfoByIds":[{
              "__typename":"SubredditPost",
              "id":"t3_nested",
              "postTitle":"Nested media",
              "permalink":"/r/Android/comments/nested/",
              "url":"https://www.reddit.com/r/Android/comments/nested/",
              "createdAt":"2026-10-07T15:47:48.255000+0000",
              "media":{
                "still":{"source":{"url":"https://i.redd.it/still.jpg","width":1,"height":2,"dimensions":{"width":1200,"height":800}}},
                "streaming":{"hlsUrl":"https://v.redd.it/nested/HLSPlaylist.m3u8","dashUrl":"https://v.redd.it/nested/DASHPlaylist.mpd","scrubberMediaUrl":"https://v.redd.it/nested/CMAF_96.mp4","duration":12,"width":10,"height":20,"dimensions":{"width":640,"height":360}}
              },
              "gallery":{
                "items":[{
                  "id":"item-id",
                  "caption":"First",
                  "url":"https://legacy.example/fallback.jpg",
                  "width":3,
                  "height":4,
                  "media":{
                    "__typename":"ImageAsset",
                    "id":"media-id",
                    "url":"https://i.redd.it/first.jpg",
                    "width":5,
                    "height":6,
                    "dimensions":{"width":100,"height":200}
                  }
                }]
              }
            }]}}
            """.trimIndent()
        val actualResponse =
            Moshi.Builder()
                .build()
                .adapter(PostsByIdsResponse::class.java)
                .fromJson(inputJson)!!
        val actualNode: GraphQlPostNode =
            requireNotNull(requireNotNull(actualResponse.data?.postsInfoByIds).single())
        val inputMapper: GraphQlPostMapper = GraphQlPostMapper()
        val actualPost: PostData = inputMapper.toPostData(actualNode)
        val actualPreview: MediaPreview = requireNotNull(actualPost.mediaPreview)
        val actualPreviewSource: ImageSource = actualPreview.images.single().imageSource
        val actualVideo: RedditVideoPreview =
            requireNotNull(requireNotNull(actualPost.media).redditVideoPreview)
        val actualGalleryItem: GalleryDataItem =
            requireNotNull(actualPost.galleryData).items.single()
        val actualMetadataItem: GalleryItem =
            requireNotNull(actualPost.mediaMetadata).items.single()
        val actualMetadataImage: GalleryImage = requireNotNull(actualMetadataItem.image)
        assertTrue(requireNotNull(actualPost.isRedditGallery))
        assertEquals(1200, actualPreviewSource.width)
        assertEquals(800, actualPreviewSource.height)
        assertEquals("https://v.redd.it/nested/HLSPlaylist.m3u8", actualVideo.fallbackUrl)
        assertEquals(640, actualVideo.width)
        assertEquals(360, actualVideo.height)
        assertEquals("First", actualGalleryItem.caption)
        assertEquals("media-id", actualGalleryItem.mediaId)
        assertEquals("media-id", actualMetadataItem.id)
        assertEquals("https://i.redd.it/first.jpg", actualMetadataImage.url)
        assertEquals(200, actualMetadataImage.height)
        assertEquals(100, actualMetadataImage.width)
    }

    @Test
    fun `maps stickied flag from a posts by ids response`() {
        val inputJson =
            """{"data":{"postsInfoByIds":[{"__typename":"SubredditPost","id":"t3_pinned","isStickied":true}]}}"""
        val actualResponse =
            Moshi.Builder()
                .build()
                .adapter(PostsByIdsResponse::class.java)
                .fromJson(inputJson)!!
        val actualNode: GraphQlPostNode =
            requireNotNull(requireNotNull(actualResponse.data?.postsInfoByIds).single())

        val actualPost: PostData = GraphQlPostMapper().toPostData(actualNode)

        assertTrue(actualPost.isStickied)
    }

    private fun animatedRedditGif(
        mp4Url: String = ANIMATED_MP4_URL,
        gifUrl: String? = ANIMATED_GIF_URL,
    ): GraphQlAnimatedMedia =
        GraphQlAnimatedMedia(
            mp4Source =
                GraphQlMediaSource(
                    url = mp4Url,
                    dimensions = GraphQlDimensions(width = 640, height = 400),
                ),
            gifSource =
                gifUrl?.let { url: String ->
                    GraphQlMediaSource(
                        url = url,
                        dimensions = GraphQlDimensions(width = 640, height = 400),
                    )
                },
        )

    private companion object {
        private const val CREATED_AT: String = "2026-10-07T15:47:48.255000+0000"
        private const val EXPECTED_CREATED_AT_SECONDS: Long = 1791388068L
        private const val INVALID_EPOCH_SECONDS: Long = 0L
        private const val STILL_PREVIEW_URL: String =
            "https://cf.preview.redd.it/5apc9mfquqyd1.gif?format=png8&s=700b39e539a15a2c4817dad73d7c89513d07f27b"
        private const val ANIMATED_GIF_URL: String =
            "https://cf.preview.redd.it/5apc9mfquqyd1.gif?auto=webp&s=7ccc503778cef711eab7eb64f31060950533e31f"
        private const val ANIMATED_MP4_URL: String =
            "https://cf.preview.redd.it/5apc9mfquqyd1.gif?width=640&format=mp4&s=ed0f929510cbbc12a3d7edd2be914037900ce959"
    }
}
