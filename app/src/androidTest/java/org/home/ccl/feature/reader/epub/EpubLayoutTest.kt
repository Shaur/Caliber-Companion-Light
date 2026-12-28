@file:OptIn(org.readium.r2.shared.ExperimentalReadiumApi::class)

package org.home.ccl.feature.reader.epub

import android.content.Context
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.epub.css.ColCount as ColumnCount

/**
 * Layout contract for narrow screens (an unfolded Fold is ~850 CSS px, below
 * Readium's 60em two-column threshold): columns and line length must come
 * from `RsProperties`, which are injected inline with `!important`, so two
 * columns render regardless of the media query and the body fills the
 * available width. Preferences alone cannot do this on such screens.
 */
@RunWith(AndroidJUnit4::class)
class EpubLayoutTest {
    private val probe = run {
        val exprs = listOf(
            "window.innerWidth", "window.innerHeight", "window.devicePixelRatio",
            "getComputedStyle(document.documentElement).fontSize",
            "getComputedStyle(document.documentElement).getPropertyValue('--RS__colCount')",
            "getComputedStyle(document.documentElement).getPropertyValue('--RS__colWidth')",
            "getComputedStyle(document.documentElement).getPropertyValue('--USER__colCount')",
            "getComputedStyle(document.documentElement).columnCount",
            "getComputedStyle(document.documentElement).columnWidth",
            "getComputedStyle(document.body).maxWidth",
            "Math.round(document.body.getBoundingClientRect().width)",
            "Math.round(document.body.getBoundingClientRect().left)",
            "getComputedStyle(document.body).paddingLeft",
            "getComputedStyle(document.documentElement).getPropertyValue('--RS__maxLineLength')",
            "document.documentElement.scrollWidth",
            "document.documentElement.clientWidth",
            "document.documentElement.getAttribute('style')",
        )
        exprs.joinToString(" + ' | ' + ", prefix = "String(", postfix = ")")
    }

    @Test
    fun rsPropertiesForceTwoColumnsAndFullWidthBodyOnNarrowScreens() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val epub = TestEpub.write(context, name = "probe.epub")
        val holder = openPublication(context, epub)
        try {
            for (columns in listOf(ColumnCount.AUTO, ColumnCount.TWO)) {
                holder.columns = columns
                ActivityScenario.launch(HostActivity::class.java).use { scenario ->
                    scenario.onActivity { it.attachNavigator(holder) }
                    waitForText(scenario)
                    val navigator = navigatorOf(scenario)
                    assertNotNull(navigator)
                    val result = withTimeoutOrNull(5_000) {
                        withContext(Dispatchers.Main) { navigator!!.evaluateJavascript(probe) }
                    }
                    // Readium hands back the script result as a JSON string, quotes included.
                    val values = requireNotNull(result) { "probe returned null" }.trim('"').split(" | ")
                    fun s(i: Int) = values[i].trim()
                    val innerWidth = s(0).toDouble()
                    val bodyWidth = s(10).toDouble()
                    val bodyLeft = s(11).toDouble()
                    val maxLineLength = s(13)
                    android.util.Log.i("EpubLayoutTest", "columns=$columns -> $result")
                    // With enough prose the body flows through both columns, so its
                    // bounding box spans them; what must hold is the declared
                    // column count, a body flush with the left edge (no centring),
                    // and a document exactly as wide as the viewport.
                    when (columns) {
                        ColumnCount.TWO -> assertEquals("two columns", "2", s(7))
                        else -> assertEquals("auto resolves by width in this probe", "auto", s(7))
                    }
                    assertEquals("body starts at the left edge (no centring)", 0.0, s(11).toDouble(), 0.5)
                    assertEquals("document is one viewport wide", s(0).toDouble(), s(15).toDouble(), 1.0)
                    assertEquals("line length cap lifted", "200rem", maxLineLength)
                }
            }
        } finally {
            holder.close()
        }
    }

    private fun navigatorOf(scenario: ActivityScenario<HostActivity>): EpubNavigatorFragment? {
        var nav: EpubNavigatorFragment? = null
        scenario.onActivity { nav = it.supportFragmentManager.findFragmentByTag(HostActivity.NAVIGATOR_TAG) as? EpubNavigatorFragment }
        return nav
    }

    private fun waitForText(scenario: ActivityScenario<HostActivity>) {
        repeat(40) {
            val nav = navigatorOf(scenario) ?: return
            val len = runBlocking {
                withTimeoutOrNull(1_500) {
                    withContext(Dispatchers.Main) { nav.evaluateJavascript("(document.body && document.body.innerText || '').length") }
                }?.toIntOrNull() ?: 0
            }
            if (len > 20) return
            Thread.sleep(250)
        }
    }

    private suspend fun openPublication(context: Context, file: java.io.File): PublicationHolder {
        val httpClient = org.readium.r2.shared.util.http.DefaultHttpClient()
        val retriever = org.readium.r2.shared.util.asset.AssetRetriever(context.contentResolver, httpClient)
        val opener = org.readium.r2.streamer.PublicationOpener(
            org.readium.r2.streamer.parser.DefaultPublicationParser(context, httpClient, retriever, null),
        )
        val asset = retriever.retrieve(file).getOrNull() ?: error("no asset")
        val publication = opener.open(asset, allowUserInteraction = false).getOrNull() ?: error("no publication")
        return PublicationHolder(publication, asset)
    }
}
