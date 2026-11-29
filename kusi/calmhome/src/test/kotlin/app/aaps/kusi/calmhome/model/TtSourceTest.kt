package app.aaps.kusi.calmhome.model

import app.aaps.core.data.model.RM
import app.aaps.core.data.model.TT
import app.aaps.core.data.model.TTPreset
import app.aaps.core.data.model.TrendArrow
import app.aaps.core.interfaces.notifications.NotificationId
import app.aaps.core.interfaces.notifications.NotificationLevel
import com.google.common.truth.Truth.assertThat
import org.junit.jupiter.api.Test

/**
 * The running temp target (design 07b, step 3): who set it (you, automation, the watch, a scene), when it ends, the
 * Target button's availability, and the owner's presets described against the profile target. Display only.
 */
class TtSourceTest {

    private val now = 1_800_000_000_000L
    private val min = 60_000L

    private fun tt(reason: TT.Reason = TT.Reason.ACTIVITY, startAgo: Long = 18, durationMin: Long = 90, scene: String? = null) =
        TtNow(id = 7, start = now - startAgo * min, duration = durationMin * min, lowMgdl = 140.0, highMgdl = 140.0, reason = reason, sceneName = scene)

    @Test
    fun `manual vs automation vs watch vs scene`() {
        assertThat(TargetRules.source(TT.Reason.ACTIVITY, sceneManaged = false)).isEqualTo(TtSource.YOU)
        assertThat(TargetRules.source(TT.Reason.EATING_SOON, sceneManaged = false)).isEqualTo(TtSource.YOU)
        assertThat(TargetRules.source(TT.Reason.HYPOGLYCEMIA, sceneManaged = false)).isEqualTo(TtSource.YOU)
        assertThat(TargetRules.source(TT.Reason.CUSTOM, sceneManaged = false)).isEqualTo(TtSource.YOU)
        assertThat(TargetRules.source(TT.Reason.AUTOMATION, sceneManaged = false)).isEqualTo(TtSource.AUTOMATION)
        assertThat(TargetRules.source(TT.Reason.WEAR, sceneManaged = false)).isEqualTo(TtSource.WATCH)
        // a scene's scoped TT is the scene's, whatever reason it stored
        TT.Reason.entries.forEach { assertThat(TargetRules.source(it, sceneManaged = true)).isEqualTo(TtSource.SCENE) }
    }

    @Test
    fun `a running TT has its end, a permanent one has none, an ended one is gone`() {
        val r = TargetRules.running(tt(), now)!!
        assertThat(r.source).isEqualTo(TtSource.YOU)
        assertThat(r.end).isEqualTo(now - 18 * min + 90 * min)
        assertThat(r.targetMgdl).isEqualTo(140.0)
        assertThat(r.isRange).isFalse()
        assertThat(TargetRules.running(tt(durationMin = 0), now)!!.end).isNull()
        assertThat(TargetRules.running(tt(durationMin = 31L * 24 * 60), now)!!.end).isNull()
        assertThat(TargetRules.running(tt(startAgo = 91, durationMin = 90), now)).isNull()
        assertThat(TargetRules.running(tt(startAgo = -10), now)).isNull()
        assertThat(TargetRules.running(null, now)).isNull()
        assertThat(TargetRules.running(tt(scene = "Sport"), now)!!.let { it.source to it.sceneName }).isEqualTo(TtSource.SCENE to "Sport")
    }

    @Test
    fun `Target availability - viewing only, role, pod fault, running, else the sheet`() {
        val r = TargetRules.running(tt(), now)
        assertThat(TargetRules.availability(viewingOnly = true, allowed = true, podFault = false, running = null)).isEqualTo(TargetAvailability.ViewingOnly)
        assertThat(TargetRules.availability(false, allowed = false, podFault = false, running = null)).isEqualTo(TargetAvailability.Locked(TargetLock.NOT_ALLOWED))
        assertThat(TargetRules.availability(false, true, podFault = true, running = r)).isEqualTo(TargetAvailability.Locked(TargetLock.POD_FAULT))
        assertThat(TargetRules.availability(false, true, podFault = false, running = r)).isEqualTo(TargetAvailability.Running)
        assertThat(TargetRules.availability(false, true, podFault = false, running = null)).isEqualTo(TargetAvailability.Normal)
    }

    @Test
    fun `Target is not hidden during a low, only locked on a pod fault or a suspended pod`() {
        fun map(bg: Double, mode: RM.Mode = RM.Mode.CLOSED_LOOP, suspended: Boolean = false, notes: List<Note> = emptyList()) = CalmStateMapper.map(
            CalmInput(
                now = now, aps = true, bgMgdl = bg, bgTimestamp = now - min, trend = TrendArrow.FLAT, mode = mode,
                pumpSuspended = suspended, lastLoopRun = now - min, notes = notes
            )
        ).target.availability
        assertThat(map(50.0)).isEqualTo(TargetAvailability.Normal)
        assertThat(map(65.0)).isEqualTo(TargetAvailability.Normal)
        assertThat(map(128.0, RM.Mode.SUSPENDED_BY_PUMP, suspended = true)).isEqualTo(TargetAvailability.Locked(TargetLock.POD_SUSPENDED))
        val fault = listOf(Note(NotificationId.OMNIPOD_POD_FAULT, NotificationLevel.URGENT, "x", now))
        assertThat(map(128.0, RM.Mode.SUSPENDED_BY_PUMP, suspended = true, notes = fault)).isEqualTo(TargetAvailability.Locked(TargetLock.POD_FAULT))
    }

    @Test
    fun `the mapper puts the running TT into the facts and the target state`() {
        val s = CalmStateMapper.map(
            CalmInput(now = now, aps = true, bgMgdl = 128.0, bgTimestamp = now - min, trend = TrendArrow.FLAT, mode = RM.Mode.CLOSED_LOOP, lastLoopRun = now - min, tt = tt())
        )
        assertThat(s.facts.tt).isNotNull()
        assertThat(s.target.running).isEqualTo(s.facts.tt)
        assertThat(s.target.availability).isEqualTo(TargetAvailability.Running)
    }

    @Test
    fun `presets keep the stored order and say lower, higher or after a low`() {
        val presets = listOf(
            TTPreset(id = "eating", displayName = "Eating soon", reason = TT.Reason.EATING_SOON, targetValue = 90.0, duration = 45 * min, isDeletable = false),
            TTPreset(id = "activity", displayName = "Activity", reason = TT.Reason.ACTIVITY, targetValue = 140.0, duration = 90 * min, isDeletable = false),
            TTPreset(id = "hypo", displayName = "Hypo", reason = TT.Reason.HYPOGLYCEMIA, targetValue = 160.0, duration = 60 * min, isDeletable = false),
            TTPreset(id = "own", name = "Sauna", reason = TT.Reason.CUSTOM, targetValue = 99.5, duration = 30 * min),
            TTPreset(id = "broken", name = "Zero", reason = TT.Reason.CUSTOM, targetValue = 0.0, duration = 30 * min)
        )
        val rows = TargetRules.presets(presets, profileTargetMgdl = 99.0)
        assertThat(rows.map { it.id }).containsExactly("eating", "activity", "hypo", "own").inOrder()
        assertThat(rows.map { it.kind }).containsExactly(PresetKind.LOWER, PresetKind.HIGHER, PresetKind.AFTER_LOW, PresetKind.SAME).inOrder()
        assertThat(rows.map { it.name }).containsExactly("Eating soon", "Activity", "Hypo", "Sauna").inOrder()
        // without a profile the sheet only names the value
        assertThat(TargetRules.presets(presets.take(2), null).map { it.kind }).containsExactly(PresetKind.SAME, PresetKind.SAME)
    }

    @Test
    fun `safety m7 - in a low a lower preset is locked, and without a profile every preset but After a low is locked`() {
        val presets = listOf(
            TTPreset(id = "eating", displayName = "Eating soon", reason = TT.Reason.EATING_SOON, targetValue = 90.0, duration = 45 * min, isDeletable = false),
            TTPreset(id = "activity", displayName = "Activity", reason = TT.Reason.ACTIVITY, targetValue = 140.0, duration = 90 * min, isDeletable = false),
            TTPreset(id = "hypo", displayName = "Hypo", reason = TT.Reason.HYPOGLYCEMIA, targetValue = 160.0, duration = 60 * min, isDeletable = false)
        )
        val withProfile = TargetRules.presets(presets, profileTargetMgdl = 99.0, low = true)
        assertThat(withProfile.map { it.locked }).containsExactly(true, false, false).inOrder()
        // no profile target known: lower and higher cannot be told apart, so only the after-low preset stays open
        val noProfile = TargetRules.presets(presets, profileTargetMgdl = null, low = true)
        assertThat(noProfile.map { it.locked }).containsExactly(true, true, false).inOrder()
        // outside a low nothing is locked
        assertThat(TargetRules.presets(presets, profileTargetMgdl = null, low = false).map { it.locked }).containsExactly(false, false, false)
    }
}
