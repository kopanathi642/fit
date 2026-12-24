package com.kopanathi.fitx

import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Configurator
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import java.io.File

/** Uses the app the way a person does: it looks at the screen, taps, types and takes pictures. */
class Phone {
    private val tools = InstrumentationRegistry.getInstrumentation()
    val app: FitxApp = tools.targetContext.applicationContext as FitxApp
    val device: UiDevice = UiDevice.getInstance(tools)
    private val shots = File(app.filesDir, "shots").apply { mkdirs() }
    private var count = shots.list()?.size ?: 0

    init {
        Configurator.getInstance().waitForIdleTimeout = 300
        Configurator.getInstance().waitForSelectorTimeout = 2000
    }

    fun open() {
        app.startActivity(
            app.packageManager.getLaunchIntentForPackage(app.packageName)!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        device.wait(Until.hasObject(By.pkg(app.packageName)), 20_000)
    }

    /** Looks at the screen again and again. The system's remembered copy is dropped each time, because on a slow test phone it can be out of date. */
    private fun look(what: BySelector, ms: Long): UiObject2? {
        val end = System.currentTimeMillis() + ms
        while (true) {
            if (Build.VERSION.SDK_INT >= 34) tools.uiAutomation.clearCache()
            device.findObject(what)?.let { return it }
            if (System.currentTimeMillis() > end) return null
            Thread.sleep(250)
        }
    }

    fun find(what: BySelector, ms: Long = 20_000): UiObject2 = look(what, ms) ?: run {
        shot("missing")
        throw AssertionError("Never saw $what. On screen: ${words().take(60)}")
    }

    fun has(what: BySelector, ms: Long = 0) = look(what, ms) != null

    fun tag(id: String): BySelector = By.res(id)

    fun text(t: String): BySelector = By.text(t)

    fun tap(what: BySelector, ms: Long = 15_000) {
        repeat(3) {
            try {
                find(what, ms).click()
                return
            } catch (
                _: StaleObjectException
            ) {
                Thread.sleep(300)
            }
        }
        throw AssertionError("Could not tap $what")
    }

    /** Scrolls the page until something shows up, then taps it. */
    fun reach(what: BySelector): UiObject2 {
        if (has(what, 1500)) return find(what)
        repeat(24) {
            val list = device.findObjects(By.scrollable(true)).maxByOrNull {
                it.visibleBounds.height()
            } ?: return find(what)
            list.setGestureMargin(120)
            list.scroll(Direction.DOWN, .35f, 900)
            if (has(what, 700)) return find(what)
        }
        return find(what, 1000)
    }

    fun type(what: BySelector, text: String) {
        val f = find(what).let {
            if (it.className == "android.widget.EditText") it else it.findObject(
                By.clazz("android.widget.EditText")
            ) ?: it
        }
        f.click()
        f.text = text
        Thread.sleep(500)
    }

    fun words(): List<String> = runCatching {
        device.findObjects(By.pkg(app.packageName).text(java.util.regex.Pattern.compile("(?s).+"))).mapNotNull {
            runCatching { it.text }.getOrNull()
        }
    }.getOrDefault(emptyList())

    fun rest(ms: Long) = Thread.sleep(ms)

    /** Puts a picture that the app made next to the screenshots. */
    fun keep(picture: File, name: String) {
        picture.copyTo(File(shots, "%02d_%s.jpg".format(count++, name)), overwrite = true)
    }

    fun shot(name: String) {
        val full = tools.uiAutomation.takeScreenshot() ?: return
        val w = 480
        val small = Bitmap.createScaledBitmap(
            full.copy(Bitmap.Config.ARGB_8888, false),
            w,
            full.height * w / full.width,
            true
        )
        File(shots, "%02d_%s.jpg".format(count++, name)).outputStream().use {
            small.compress(Bitmap.CompressFormat.JPEG, 82, it)
        }
    }
}
