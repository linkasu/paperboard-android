package su.linka.linkapaperboard

import android.app.AlertDialog
import android.content.Context
import android.content.ContextWrapper
import android.content.DialogInterface
import android.content.Intent
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.view.View
import android.widget.TextView
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowAlertDialog
import org.robolectric.shadows.ShadowTextToSpeech
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class TtsDialogTest {
    private val context: Context = RuntimeEnvironment.getApplication()
    private val controller = Robolectric.buildActivity(MainActivity::class.java)
    private val engine: ShadowTextToSpeech
        get() = Shadow.extract(ShadowTextToSpeech.getLastTextToSpeechInstance())

    @Before
    fun setUp() {
        Cookie.resetForTests(context)
        Cookie.from(context).acknowledgePrivacyNotice()
    }

    @After
    fun tearDown() {
        if (!controller.get().isDestroyed) controller.pause().stop().destroy()
        Cookie.resetForTests(context)
    }

    private fun finishInit(status: Int = TextToSpeech.SUCCESS) {
        engine.onInitListener.onInit(status)
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun languageDialog(): AlertDialog {
        val dialog = assertNotNull(ShadowAlertDialog.getLatestAlertDialog())
        assertTrue(dialog.isShowing)
        val contexts = generateSequence(dialog.context) { (it as? ContextWrapper)?.baseContext }
        assertTrue(contexts.any { it === controller.get() }, "TTS dialog has no Activity window")
        assertEquals(
            context.getString(R.string.install_tts),
            dialog.findViewById<TextView>(android.R.id.message).text.toString()
        )
        return dialog
    }

    @Test
    fun missingLanguageDialogBelongsToActiveScreen() {
        controller.setup()
        finishInit()
        val dialog = languageDialog()
        controller.pause().stop().destroy()
        assertFalse(dialog.isShowing)
        assertTrue(engine.isShutdown)
    }

    @Test
    fun backgroundInitWaitsForResumeAndDoesNotStackDialogs() {
        controller.setup().pause().stop()
        finishInit()
        assertNull(ShadowAlertDialog.getLatestAlertDialog())
        controller.restart().start().resume()
        val dialog = languageDialog()
        finishInit()
        assertSame(dialog, languageDialog())
    }

    @Test
    fun oldEngineCannotPromptAfterScreenWasDestroyed() {
        controller.setup()
        val listener = engine.onInitListener
        listener.onInit(TextToSpeech.SUCCESS)
        controller.pause().stop().destroy()
        listener.onInit(TextToSpeech.SUCCESS)
        shadowOf(Looper.getMainLooper()).idle()
        assertNull(ShadowAlertDialog.getLatestAlertDialog())
    }

    @Test
    fun languagePromptWaitsForPrivacyNotice() {
        Cookie.resetForTests(context)
        controller.setup()
        val privacy = assertNotNull(ShadowAlertDialog.getLatestAlertDialog())
        finishInit()
        assertSame(privacy, ShadowAlertDialog.getLatestAlertDialog())
        privacy.cancel()
        shadowOf(Looper.getMainLooper()).idle()
        languageDialog()
        assertFalse(Cookie.from(context).privacyNoticeAcknowledged)
    }

    @Test
    fun compatibleLanguageWithoutExactRegionStillSpeaks() {
        ShadowTextToSpeech.addLanguageAvailability(Locale.forLanguageTag(Locale.getDefault().language))
        val screen = controller.setup().get()
        finishInit()
        assertNull(ShadowAlertDialog.getLatestAlertDialog())
        screen.findViewById<TextView>(R.id.textView).text = "Hello"
        screen.findViewById<View>(R.id.button_say).performClick()
        assertEquals("Hello", engine.lastSpokenText)
    }

    @Test
    fun installActionOpensSpeechEngineListing() {
        val screen = controller.setup().get()
        finishInit()
        languageDialog().getButton(DialogInterface.BUTTON_POSITIVE).performClick()
        shadowOf(Looper.getMainLooper()).idle()
        val intent = shadowOf(screen).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, intent.action)
        assertEquals("market://details?id=com.google.android.tts", intent.dataString)
    }

    @Test
    fun failedInitDoesNotShowAnUnsupportedLanguagePrompt() {
        controller.setup()
        finishInit(TextToSpeech.ERROR)
        assertNull(ShadowAlertDialog.getLatestAlertDialog())
    }
}
