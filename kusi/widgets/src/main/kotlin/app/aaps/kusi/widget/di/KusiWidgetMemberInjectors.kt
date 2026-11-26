package app.aaps.kusi.widget.di

import app.aaps.core.interfaces.di.FeatureMemberInjectors
import app.aaps.kusi.widget.KusiWidget
import app.aaps.kusi.widget.WidgetBolusActivity
import app.aaps.kusi.widget.WidgetWizardActivity
import app.aaps.ui.widget.LockWidget
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ClassKey
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.IntoMap
import dev.zacsweers.metro.MembersInjector
import dev.zacsweers.metro.Provides

/**
 * KUSI: phone widgets. Member injectors of the kusi widget providers and activities, contributed to the app graph
 * from this module (same shape as UiMemberInjectors; no stock file is edited).
 */
@ContributesTo(AppScope::class)
@BindingContainer
object KusiWidgetMemberInjectors {

    @Provides
    @FeatureMemberInjectors
    @IntoMap
    @ClassKey(KusiWidget::class)
    fun bindKusiWidget(injector: MembersInjector<KusiWidget>): MembersInjector<*> = injector

    @Provides
    @FeatureMemberInjectors
    @IntoMap
    @ClassKey(LockWidget::class)
    fun bindLockWidget(injector: MembersInjector<LockWidget>): MembersInjector<*> = injector

    @Provides
    @FeatureMemberInjectors
    @IntoMap
    @ClassKey(WidgetBolusActivity::class)
    fun bindWidgetBolusActivity(injector: MembersInjector<WidgetBolusActivity>): MembersInjector<*> = injector

    @Provides
    @FeatureMemberInjectors
    @IntoMap
    @ClassKey(WidgetWizardActivity::class)
    fun bindWidgetWizardActivity(injector: MembersInjector<WidgetWizardActivity>): MembersInjector<*> = injector
}
