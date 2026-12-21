package com.caresync.app.data.model

import androidx.annotation.DrawableRes
import com.caresync.app.R

/***
 * Client-side user information
 * used for
 */
data class UserProfile (
    val user: User,
    val displayName: Name = user.name,
    val relation: String = "",
    @DrawableRes val profileImage: Int = R.drawable.portrait_placeholder_250px
)

