package com.chenyun.boltgroupdesigner

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test

class DesignJourneyTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun defaultProjectCanBeCalculated() {
        compose.onNodeWithText("开始螺栓组设计").performScrollTo().performClick()
        repeat(4) { compose.onNodeWithText("下一步").performClick() }
        compose.onNodeWithText("开始计算").performClick()
        compose.onNodeWithText("无载荷").assertIsDisplayed()
        compose.onNodeWithText("螺栓明细").performClick()
        compose.onAllNodesWithText("合成剪力大小").onFirst().assertIsDisplayed()
    }
}
