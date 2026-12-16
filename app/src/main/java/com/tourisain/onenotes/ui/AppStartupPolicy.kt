package com.tourisain.onenotes.ui

/**
 * 启动就绪判定：更新公告弹窗与 Google Play 版本检查共用这一个门槛。
 *
 * 删除新手引导页后，「引导是否完成」不再参与判定 —— 偏好已加载且法务已同意即就绪。
 * [onboardingCompletedAt] 保留在签名里：它曾经是判定条件之一，
 * 留着能让调用点与回归用例都显式表达「引导未完成也照样 ready」。
 */
internal object AppStartupPolicy {
    fun readyForApp(
        isPreferencesLoaded: Boolean,
        legalAcceptedAt: Long,
        onboardingCompletedAt: Long,
    ): Boolean = isPreferencesLoaded && legalAcceptedAt > 0L
}
