package com.file.manager.v2.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.pager.PagerState
import kotlin.math.abs
import top.yukonga.miuix.kmp.nav.transition.NavMotion
import top.yukonga.miuix.kmp.nav.transition.NavSettleSpec
import top.yukonga.miuix.kmp.nav.transition.NavTransition
import top.yukonga.miuix.kmp.nav.transition.NavTransitions

val SmoothTransition: NavTransition = object : NavTransition by NavTransitions.MiuixDefault {
    override val motion = NavMotion(
        commit = NavSettleSpec.Spring(stiffness = 100f),
        cancel = NavSettleSpec.Spring(stiffness = 100f),
        programmatic = NavSettleSpec.Tween(durationMillis = 700, easing = FastOutSlowInEasing)
    )
}

suspend fun PagerState.slideTo(page: Int) {
    val distance = abs(page - currentPage)
    animateScrollToPage(page, animationSpec = tween(450 + 150 * distance, easing = FastOutSlowInEasing))
}
