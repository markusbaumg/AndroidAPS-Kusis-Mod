package app.aaps.wear.kusi

import app.aaps.core.interfaces.rx.weardata.EventData
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/** KUSI: wear battery. One resend request per 3 s; nothing else is held back. */
class KusiResendDebounceTest {

    private var now = 50_000L
    private val debounce = KusiResendDebounce { now }

    @Test
    fun `resend requests within the window are skipped`() {
        assertThat(debounce.skip(EventData.ActionResendData("BaseWatchFace::onCreate"))).isFalse()
        now += 40
        assertThat(debounce.skip(EventData.ActionResendData("HaloWatchface"))).isTrue()
        now += KusiResendDebounce.WINDOW_MS - 41
        assertThat(debounce.skip(EventData.ActionResendData("MainMenuActivity"))).isTrue()
        now += 1
        assertThat(debounce.skip(EventData.ActionResendData("MainMenuActivity"))).isFalse()
    }

    @Test
    fun `a skipped request does not extend the window`() {
        debounce.skip(EventData.ActionResendData("a"))
        now += 2_000
        assertThat(debounce.skip(EventData.ActionResendData("b"))).isTrue()
        now += 1_000
        assertThat(debounce.skip(EventData.ActionResendData("c"))).isFalse()
    }

    @Test
    fun `other messages always pass, also treatments and confirms`() {
        debounce.skip(EventData.ActionResendData("a"))
        listOf(
            EventData.ActionBolusPreCheck(1.0, 0),
            EventData.ActionBolusConfirmed(7L),
            EventData.ActionWizardConfirmed(8L),
            EventData.CancelBolus(1L),
            EventData.ActionPong(1L, 34),
        ).forEach { repeat(3) { _ -> assertThat(debounce.skip(it)).isFalse() } }
    }

    @Test
    fun `a clock that went back lets the next request through`() {
        debounce.skip(EventData.ActionResendData("a"))
        now -= 10_000
        assertThat(debounce.skip(EventData.ActionResendData("b"))).isFalse()
    }
}
