package com.file.manager.v2.ui

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.pager.PagerState

suspend fun PagerState.slideTo(page: Int) {
    animateScrollToPage(page, animationSpec = spring(stiffness = Spring.StiffnessMediumLow))
}
