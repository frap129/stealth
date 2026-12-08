package com.cosmos.unreddit.data.remote.api.reddit

import java.io.IOException

/**
 * Reddit hides [target] (a subreddit name or permalink) from this session, for example because the community is
 * age gated. [isLoggedIn] is true when the logged-in account was also refused.
 */
class LoginRequiredContentException(
    val target: String,
    val isLoggedIn: Boolean = false,
) : IOException("Reddit restricts $target for this session")

/** `PostsByIds` returned no readable post. The post may be deleted, or hidden from this session. */
class PostUnavailableException : IOException("Post not found")
