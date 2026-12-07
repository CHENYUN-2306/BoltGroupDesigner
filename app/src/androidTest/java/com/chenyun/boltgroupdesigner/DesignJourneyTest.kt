package com.chenyun.boltgroupdesigner

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test

class DesignJourneyTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun defaultProjectCanBeCalculated() {
        compose.onNodeWithText("开始螺栓组设计").performScrollTo().performClick()
        repeat(5) { compose.onNodeWithText("下一步").performClick() }
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("load-assembly").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("load-assembly").assertIsDisplayed()
        assertVisibleWithoutScrolling("field-Fz")
        compose.onNodeWithText("力矩",substring=false).performClick()
        assertVisibleWithoutScrolling("field-Mz")
        compose.onNodeWithText("作用力",substring=false).performClick()
        compose.onNodeWithText("下一步").performClick()
        compose.onNodeWithText("开始计算").performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText("无载荷").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("无载荷").assertIsDisplayed()
        compose.onNodeWithText("螺栓明细").performClick()
        compose.onAllNodesWithText("合成剪力大小").onFirst().performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("设计").performClick()
        compose.onNodeWithText("上一步").performClick()
        compose.onNodeWithTag("field-Fz").performScrollTo().performTextReplacement("2")
        compose.onNodeWithText("结果", substring = false).performClick()
        compose.onNodeWithText("未计算").assertIsDisplayed()
        compose.onNodeWithText("设计").performClick()
        compose.onNodeWithText("下一步").performClick()
        compose.onNodeWithText("开始计算").performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithText("六分量分布已完成").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("六分量分布已完成").assertIsDisplayed()
        compose.onNodeWithText("失效模式").performClick()
        compose.onNodeWithText("接触面分离").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("计算过程").performClick()
        compose.onNodeWithText("复制为文本").assertIsDisplayed()
        compose.onAllNodesWithTag("formula-block").onFirst().performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("受力图形").performClick()
        compose.onNodeWithContentDescription("螺栓组空间受力示意，4 个螺栓。可通过视角菜单切换方向。").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("三维",substring=false).performClick()
        compose.waitUntil(10_000) { compose.onAllNodesWithTag("solid-view").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("solid-view").performTouchInput { swipeLeft() }.assertIsDisplayed()
        compose.onNodeWithText("全屏",substring=false).performClick()
        compose.onNodeWithText("退出全屏").assertIsDisplayed().performClick()
        compose.onNodeWithText("二维工程图").performClick()
        compose.onNodeWithTag("plan-view").assertIsDisplayed()
        compose.onNodeWithText("切换三维").performClick()
        compose.onNodeWithTag("solid-view").assertIsDisplayed()
    }

    private fun assertVisibleWithoutScrolling(tag: String) {
        try { compose.onNodeWithTag(tag).assertIsDisplayed() }
        catch (error: AssertionError) { throw AssertionError("Load page viewport: $tag must be visible without scrolling",error) }
    }
}
