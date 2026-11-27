package app.aaps.wear.kusi

import android.content.res.Resources
import app.aaps.core.interfaces.rx.weardata.EventData
import app.aaps.wear.R
import app.aaps.wear.interaction.actions.BackgroundActionActivity
import app.aaps.wear.interaction.actions.BolusActivity
import app.aaps.wear.tile.Action
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import java.io.File

/** KUSI: insulin-only input. The user-action tile's insulin button and the treatment screen without carbs. */
class KusiInsulinOnlyTest {

    private val resources: Resources = mock { on { getString(R.string.action_insulin) } doReturn "Insulin" }

    private fun user(n: Int) = Action(
        buttonText = "U$n", activityClass = BackgroundActionActivity::class.java.name, iconRes = R.drawable.ic_user_options,
        action = EventData.ActionUserActionPreCheck("id$n", "U$n"), message = "User Action Requested"
    )

    @Test
    fun `the tile starts with the insulin input and keeps two user actions, as 3_4`() {
        val tile = KusiInsulinOnly.userActionTile(resources, (1..4).map(::user))
        // 3.4.2.6 kusi UserActionSource: Insulin first, then user actions while userList.size < 3
        assertThat(tile.map { it.buttonText }).containsExactly("Insulin", "U1", "U2").inOrder()
        assertThat(KusiInsulinOnly.userActionTile(resources, (1..2).map(::user)).map { it.buttonText }).containsExactly("Insulin", "U1", "U2").inOrder()
        val insulin = tile[0]
        assertThat(insulin.activityClass).isEqualTo(BolusActivity::class.java.name)
        assertThat(insulin.iconRes).isEqualTo(R.drawable.ic_bolus)
        // opens the input screen; nothing is sent to the phone by the tap itself
        assertThat(insulin.action).isNull()
        assertThat(insulin.message).isNull()
        assertThat(KusiInsulinOnly.tileResources).contains(R.drawable.ic_bolus)
    }

    @Test
    fun `the user actions keep what they send, only the toast goes`() {
        val tile = KusiInsulinOnly.userActionTile(resources, listOf(user(1)))
        assertThat(tile[1].action).isEqualTo(EventData.ActionUserActionPreCheck("id1", "U1"))
        assertThat(tile[1].activityClass).isEqualTo(BackgroundActionActivity::class.java.name)
        assertThat(tile[1].iconRes).isEqualTo(R.drawable.ic_user_options)
        assertThat(tile[1].message).isNull()
        assertThat(KusiInsulinOnly.userActionTile(resources, emptyList()).map { it.buttonText }).containsExactly("Insulin")
    }

    @Test
    fun `the treatment screen shows insulin, then the confirm page`() {
        assertThat(KusiInsulinOnly.TREATMENT_PAGES).isEqualTo(2)
        // stock pages: 0 insulin, 1 carbs, 2 (else) confirm
        assertThat((0 until KusiInsulinOnly.TREATMENT_PAGES).map(KusiInsulinOnly::treatmentPage)).containsExactly(0, 2).inOrder()
    }

    @Test
    fun `the treatment screen and the tile source carry the marked hooks`() {
        val root = File("src/main/kotlin/app/aaps/wear").absoluteFile
        val treatment = File(root, "interaction/actions/TreatmentActivity.kt").readText()
        assertThat(treatment).contains("rememberPagerState(pageCount = { app.aaps.wear.kusi.KusiInsulinOnly.TREATMENT_PAGES }) // KUSI: insulin-only input")
        assertThat(treatment).contains("when (app.aaps.wear.kusi.KusiInsulinOnly.treatmentPage(page)) { // KUSI: insulin-only input")
        // the confirm still sends the stock request; carbs stay 0 without their page
        assertThat(treatment).contains("rxBus.send(EventWearToMobile(ActionBolusPreCheck(insulin, carbs)))")
        assertThat(treatment).contains("var carbs by remember { mutableStateOf(0.0) }")
        val source = File(root, "tile/source/UserActionSource.kt").readText()
        assertThat(source).contains("return app.aaps.wear.kusi.KusiInsulinOnly.userActionTile(context.resources, userList) // KUSI: insulin-only input")
        assertThat(source).contains("listOf(R.drawable.ic_user_options) + app.aaps.wear.kusi.KusiInsulinOnly.tileResources")
    }
}
