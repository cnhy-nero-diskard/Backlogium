package com.example.backlogium.domain

/** Verified for the same regional purchase offer as the price that carries it. */
data class WishlistSaleDeadline(
    val endsAt: Long,
    val verifiedAt: Long,
    val source: String,
    val storefront: String,
    val offerId: String,
) {
    init {
        require(verifiedAt > 0 && endsAt > verifiedAt)
        require(source.isNotBlank() && storefront.isNotBlank() && offerId.isNotBlank())
    }
}

data class WishlistSaleCountdown(
    val endsAt: Long,
    val minutesLeft: Long,
    val urgency: Urgency,
) {
    enum class Urgency { NONE, SOON, IMMINENT }
}

internal fun WishlistSaleDeadline.countdownAt(now: Long): WishlistSaleCountdown {
    val remaining = endsAt - now
    val minutes = if (remaining >= HOUR) remaining / HOUR * 60 else remaining / MINUTE
    val urgency = when {
        remaining < DAY -> WishlistSaleCountdown.Urgency.IMMINENT
        remaining <= 2 * DAY -> WishlistSaleCountdown.Urgency.SOON
        else -> WishlistSaleCountdown.Urgency.NONE
    }
    return WishlistSaleCountdown(endsAt, minutes, urgency)
}

internal fun WishlistSaleDeadline.nextCountdownChangeAt(now: Long): Long {
    val remaining = endsAt - now
    val resolution = if (remaining >= HOUR) HOUR else MINUTE
    val nextAmountChange = now + remaining % resolution + 1
    val entersSoon = endsAt - 2 * DAY
    return if (entersSoon > now) minOf(nextAmountChange, entersSoon) else nextAmountChange
}

private const val MINUTE = 60_000L
private const val HOUR = 60 * MINUTE
private const val DAY = 24 * HOUR
