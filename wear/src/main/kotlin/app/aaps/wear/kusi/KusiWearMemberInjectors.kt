package app.aaps.wear.kusi

import app.aaps.core.interfaces.di.FeatureMemberInjectors
import app.aaps.wear.interaction.actions.QuickBolusActivity
import app.aaps.wear.watchfaces.HaloWatchface
import app.aaps.wear.watchfaces.glass.GlassWatchface
import app.aaps.wear.watchfaces.orbit.OrbitWatchface
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ClassKey
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.IntoMap
import dev.zacsweers.metro.MembersInjector
import dev.zacsweers.metro.Provides

/**
 * KUSI: watch faces. Member injectors of the kusi Android entry points (the Halo, Glass and Orbit faces and the
 * quick-bolus picker), contributed to the wear graph next to the stock `WearMemberInjectors`, which stays untouched.
 * Each of these classes calls `injectMetroMembers(this)` in its `onCreate` and lands here.
 */
@ContributesTo(AppScope::class)
@BindingContainer
object KusiWearMemberInjectors {

    @Provides
    @FeatureMemberInjectors
    @IntoMap
    @ClassKey(HaloWatchface::class)
    fun bindHaloWatchface(injector: MembersInjector<HaloWatchface>): MembersInjector<*> = injector

    @Provides
    @FeatureMemberInjectors
    @IntoMap
    @ClassKey(GlassWatchface::class)
    fun bindGlassWatchface(injector: MembersInjector<GlassWatchface>): MembersInjector<*> = injector

    @Provides
    @FeatureMemberInjectors
    @IntoMap
    @ClassKey(OrbitWatchface::class)
    fun bindOrbitWatchface(injector: MembersInjector<OrbitWatchface>): MembersInjector<*> = injector

    @Provides
    @FeatureMemberInjectors
    @IntoMap
    @ClassKey(QuickBolusActivity::class)
    fun bindQuickBolusActivity(injector: MembersInjector<QuickBolusActivity>): MembersInjector<*> = injector
}
