@file:OptIn(org.readium.r2.shared.ExperimentalReadiumApi::class)

package org.home.ccl.feature.reader.epub

import android.content.Context
import android.os.Bundle
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.FragmentFactory
import androidx.fragment.app.FragmentContainerView
import androidx.fragment.app.commitNow
import org.readium.r2.navigator.epub.EpubNavigatorFactory
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.epub.css.Length
import org.readium.r2.navigator.epub.css.RsProperties
import org.readium.r2.navigator.epub.css.ColCount as ColumnCount
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.util.asset.Asset

/**
 * Debug-only host for the Readium navigator rotation regression test.
 *
 * It lives in the app process (declared in the debug manifest) so the test
 * can drive a real FragmentManager restoration, while staying out of
 * release builds.
 *
 * Only layout/CSS probes use it. Activity recreation is covered by the
 * end-to-end test against the real EpubReaderActivity, because a bare host
 * does not reproduce the reader's behaviour across recreation.
 */
class HostActivity : FragmentActivity() {
    private var publicationHolder: PublicationHolder? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        publicationHolder = lastPublicationHolder
        publicationHolder?.let { holder ->
            supportFragmentManager.fragmentFactory = holder.fragmentFactory(this)
        }
        val root = FrameLayout(this)
        root.addView(
            FragmentContainerView(this).apply { id = android.R.id.custom },
            FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT),
        )
        setContentView(root)
        super.onCreate(savedInstanceState)
    }

    fun attachNavigator(holder: PublicationHolder) {
        lastPublicationHolder = holder
        if (supportFragmentManager.findFragmentByTag(NAVIGATOR_TAG) != null) return
        supportFragmentManager.fragmentFactory = holder.fragmentFactory(this)
        val fragment = supportFragmentManager.fragmentFactory.instantiate(
            classLoader,
            EpubNavigatorFragment::class.java.name,
        )
        supportFragmentManager.commitNow {
            setReorderingAllowed(true)
            replace(android.R.id.custom, fragment, NAVIGATOR_TAG)
        }
    }

    companion object {
        const val NAVIGATOR_TAG = "epub_navigator_test"

        @Volatile
        var lastPublicationHolder: PublicationHolder? = null
    }
}

/** Keeps an opened publication alive across activity recreations in the test. */
class PublicationHolder(
    private val publication: Publication,
    private val asset: Asset,
) {
    /** Column preference used when a navigator is created; probes vary it. */
    @Volatile
    var columns: ColumnCount = ColumnCount.AUTO

    fun fragmentFactory(activity: FragmentActivity): FragmentFactory =
        EpubNavigatorFactory(publication).createFragmentFactory(
            initialLocator = publication.locatorFromLink(publication.readingOrder.first()),
            readingOrder = null,
            initialPreferences = EpubPreferences(),
            listener = activity as? EpubNavigatorFragment.Listener,
            paginationListener = null,
            configuration = EpubNavigatorFragment.Configuration(
                readiumCssRsProperties = RsProperties(
                    colCount = columns,
                    colWidth = Length.Px(320.0),
                    maxLineLength = Length.Rem(200.0),
                ),
            ),
        )

    fun close() {
        publication.close()
        asset.close()
    }
}
