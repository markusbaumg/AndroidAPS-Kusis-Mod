package app.aaps.wear.kusi

import app.aaps.core.interfaces.rx.weardata.EventData
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/** KUSI: wear battery. One resend request per 3 s; nothing else is held back. */
class KusiResendDebounceTest {

    private var now = 50_000L
    private val debounce = KusiResendDebounce { now }
    private fun skip(payload: EventData, nodeKnown: Boolean = true) = debounce.skip(payload, nodeKnown)

    @Test
    fun `resend requests within the window are skipped`() {
        assertThat(skip(EventData.ActionResendData("BaseWatchFace::onCreate"))).isFalse()
        now += 40
        assertThat(skip(EventData.ActionResendData("HaloWatchface"))).isTrue()
        now += KusiResendDebounce.WINDOW_MS - 41
        assertThat(skip(EventData.ActionResendData("MainMenuActivity"))).isTrue()
        now += 1
        assertThat(skip(EventData.ActionResendData("MainMenuActivity"))).isFalse()
    }

    @Test
    fun `a skipped request does not extend the window`() {
        skip(EventData.ActionResendData("a"))
        now += 2_000
        assertThat(skip(EventData.ActionResendData("b"))).isTrue()
        now += 1_000
        assertThat(skip(EventData.ActionResendData("c"))).isFalse()
    }

    @Test
    fun `a request without a phone node passes and does not use up the window`() {
        // a face asks before the capability lookup found the phone: sendMessage drops it ("No node selected")
        assertThat(skip(EventData.ActionResendData("BaseWatchFace::onCreate"), nodeKnown = false)).isFalse()
        now += 20
        assertThat(skip(EventData.ActionResendData("HaloWatchface"), nodeKnown = false)).isFalse()
        // the request 4.x posts behind the lookup is the first one with a node: it goes out
        now += 30
        assertThat(skip(EventData.ActionResendData("DataLayerListenerServiceWear::onCreate"), nodeKnown = true)).isFalse()
        // and starts the window
        now += 100
        assertThat(skip(EventData.ActionResendData("MainMenuActivity"), nodeKnown = true)).isTrue()
    }

    @Test
    fun `other messages always pass, also treatments and confirms`() {
        skip(EventData.ActionResendData("a"))
        listOf(
            EventData.ActionBolusPreCheck(1.0, 0),
            EventData.ActionBolusConfirmed(7L),
            EventData.ActionWizardConfirmed(8L),
            EventData.CancelBolus(1L),
            EventData.ActionPong(1L, 34),
        ).forEach { repeat(3) { _ -> assertThat(skip(it)).isFalse(); assertThat(skip(it, nodeKnown = false)).isFalse() } }
    }

    @Test
    fun `a clock that went back lets the next request through`() {
        skip(EventData.ActionResendData("a"))
        now -= 10_000
        assertThat(skip(EventData.ActionResendData("b"))).isFalse()
    }
}
