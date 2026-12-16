package com.tourisain.onenotes.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 启动就绪判定的纯函数用例。
 *
 * 删除新手引导页后最容易回归的是「首启不再弹更新公告、不再做 Google Play 版本检查」：
 * readyForApp 一旦重新依赖引导是否完成，首启就会永远卡在未就绪。
 */
class AppStartupPolicyTest {
    @Test
    fun readyForAppIgnoresOnboardingCompletion() {
        assertTrue(
            AppStartupPolicy.readyForApp(
                isPreferencesLoaded = true,
                legalAcceptedAt = 1_700_000_000_000L,
                onboardingCompletedAt = 0L,
            ),
        )
    }

    @Test
    fun readyForAppIsAlsoTrueForReturningUsers() {
        assertTrue(
            AppStartupPolicy.readyForApp(
                isPreferencesLoaded = true,
                legalAcceptedAt = 1_700_000_000_000L,
                onboardingCompletedAt = 1_700_000_000_000L,
            ),
        )
    }

    @Test
    fun readyForAppRequiresLegalAcceptance() {
        assertFalse(
            AppStartupPolicy.readyForApp(
                isPreferencesLoaded = true,
                legalAcceptedAt = 0L,
                onboardingCompletedAt = 1_700_000_000_000L,
            ),
        )
    }

    @Test
    fun readyForAppRequiresLoadedPreferences() {
        assertFalse(
            AppStartupPolicy.readyForApp(
                isPreferencesLoaded = false,
                legalAcceptedAt = 1_700_000_000_000L,
                onboardingCompletedAt = 1_700_000_000_000L,
            ),
        )
    }
}
