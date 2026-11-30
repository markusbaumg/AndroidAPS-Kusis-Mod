package app.aaps.kusi.whatif.engine.fakes

import app.aaps.core.interfaces.profile.Profile

/**
 * The two profile values autoISF() reads: the profile ISF and the profile target, both mg/dL.
 * On the phone OapsProfileAutoIsf.sens == profile.getProfileIsfMgdl() (the AutoISF plugin answers null to
 * getIsfMgdl), and target_bg without a temp target == verifyHardLimits(profile.getTargetMgdl()).
 */
class RunProfile(private val isfMgdl: Double, private val targetMgdl: Double) : Profile by strict<Profile>() {

    override fun getProfileIsfMgdl(): Double = isfMgdl
    override fun getTargetMgdl(): Double = targetMgdl
}
