package com.beiti.budget
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.*
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
@RunWith(AndroidJUnit4::class)
class LaunchTest {
 @get:Rule val rule=createAndroidComposeRule<MainActivity>()
 @Test fun firstLaunchRendersAndNavigates(){rule.waitUntil(20000){rule.onAllNodesWithText("صافي المعاش المخطط").fetchSemanticsNodes().isNotEmpty()};rule.onNodeWithText("صافي المعاش المخطط").assertExists();rule.onNodeWithContentDescription("إضافة عملية").performClick();rule.onNodeWithText("عملية مالية جديدة").assertExists();rule.onNodeWithText("إلغاء").performClick()}
}
