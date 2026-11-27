package app.aaps.wear.kusi

import android.content.res.Resources
import app.aaps.wear.R
import app.aaps.wear.interaction.actions.BolusActivity
import app.aaps.wear.tile.Action
import app.aaps.wear.tile.source.StaticTileSource.StaticAction

/**
 * KUSI: insulin-only watch input (port of the 3.4.2.6 kusi UserActionSource and TreatmentActivity changes, owner's
 * choice: "I don't want carbs input, just the insulin").
 *
 * - The user-action tile starts with an "Insulin" button that opens the stock insulin input (BolusActivity, the same as
 *   the Actions tile's "bolus" button), followed by at most [MAX_USER_ACTIONS] user actions, without the stock
 *   "User Action Requested" toast (the phone's confirm screen follows the tap anyway).
 * - The treatment screen (TreatmentActivity) has no carbs page: insulin, then the confirm page. The confirm sends the
 *   stock `ActionBolusPreCheck(insulin, carbs = 0)`, exactly what BolusActivity sends.
 *
 * Input UI only: what the phone is asked for and how it checks and confirms it are unchanged.
 */
object KusiInsulinOnly {

    /**
     * User actions after the insulin button: three buttons in all, as 3.4.2.6 kusi (`userList.size < 3` after adding
     * Insulin). Stock 4.x shows up to four user actions.
     */
    const val MAX_USER_ACTIONS = 2

    /** Pages of the treatment screen: insulin and confirm. */
    const val TREATMENT_PAGES = 2

    /** The stock page shown at [page] of the treatment screen (stock: 0 insulin, 1 carbs, 2 confirm). */
    fun treatmentPage(page: Int): Int = if (page <= 0) 0 else 2

    /** The user-action tile's buttons: the insulin button, then the first [MAX_USER_ACTIONS] of [stock], no toast. */
    fun userActionTile(resources: Resources, stock: List<Action>): List<Action> =
        listOf<Action>(insulinButton(resources)) + stock.take(MAX_USER_ACTIONS).map {
            Action(buttonText = it.buttonText, buttonTextSub = it.buttonTextSub, activityClass = it.activityClass, iconRes = it.iconRes, action = it.action, message = null)
        }

    fun insulinButton(resources: Resources): Action = StaticAction(
        settingName = "bolus",
        buttonText = resources.getString(R.string.action_insulin),
        iconRes = R.drawable.ic_bolus,
        activityClass = BolusActivity::class.java.name,
    )

    /** Drawables the user-action tile needs in addition to the stock ones. */
    val tileResources: List<Int> = listOf(R.drawable.ic_bolus)
}
