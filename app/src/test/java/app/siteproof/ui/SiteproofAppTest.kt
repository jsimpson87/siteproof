package app.siteproof.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.siteproof.ui.theme.SiteproofTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SiteproofAppTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun jobsScreen_showsTitleAndEmptyState_lightTheme() {
        compose.setContent { SiteproofTheme(darkTheme = false) { SiteproofApp() } }

        compose.onNodeWithText("Jobs").assertIsDisplayed()
        compose.onNodeWithText("No jobs yet").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "night")
    fun jobsScreen_rendersInDarkTheme() {
        compose.setContent { SiteproofTheme(darkTheme = true) { SiteproofApp() } }

        compose.onNodeWithText("No jobs yet").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w320dp-h480dp")
    fun jobsScreen_fitsSmallPhone() {
        compose.setContent { SiteproofTheme { SiteproofApp() } }

        compose.onNodeWithText("No jobs yet").assertIsDisplayed()
    }
}
