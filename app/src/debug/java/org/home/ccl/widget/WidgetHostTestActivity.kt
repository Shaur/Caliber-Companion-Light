package org.home.ccl.widget

import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.activity.ComponentActivity

/**
 * Debug-only full-screen host for one widget view; the background is white so widget pixels are
 * tellable on a screenshot. Lives in the app process (unlike a test-manifest activity), which
 * ActivityScenario requires.
 */
class WidgetHostTestActivity : ComponentActivity() {
    private lateinit var root: FrameLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        root = FrameLayout(this).apply { setBackgroundColor(0xFF4CAF50.toInt()) }   // green: transparency is obvious
        setContentView(root)
    }

    fun show(view: View) {
        root.removeAllViews()
        root.addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
    }
}
