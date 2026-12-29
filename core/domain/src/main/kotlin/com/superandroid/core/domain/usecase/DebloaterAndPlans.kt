package com.superandroid.core.domain.usecase

import com.superandroid.core.domain.model.ActionPlan
import com.superandroid.core.domain.model.CleanCandidate
import com.superandroid.core.domain.model.DebloatTier
import com.superandroid.core.domain.model.DeleteMode
import com.superandroid.core.domain.safety.PathSafetyPolicy
import kotlinx.collections.immutable.toImmutableList
import java.util.UUID

/**
 * Curated offline UAD-style system debloater catalog with explicit impact descriptions.
 * Critical packages are visibly locked and hard-blocked even under Root.
 */
data class DebloatCatalogEntry(
    val packageName: String,
    val tier: DebloatTier,
    val category: String,
    val impactSummary: String,
)

object DebloaterCatalog {
    private val entries =
        listOf(
            DebloatCatalogEntry(
                "com.facebook.services",
                DebloatTier.RECOMMENDED,
                "Social",
                "Preinstalled Meta background updater service.",
            ),
            DebloatCatalogEntry("com.facebook.system", DebloatTier.RECOMMENDED, "Social", "Preinstalled Meta app installer stub."),
            DebloatCatalogEntry("com.facebook.appmanager", DebloatTier.RECOMMENDED, "Social", "Preinstalled Meta app manager telemetry."),
            DebloatCatalogEntry("com.microsoft.appmanager", DebloatTier.ADVANCED, "OEM", "Link to Windows companion integration."),
            DebloatCatalogEntry(
                "com.samsung.android.bixby.agent",
                DebloatTier.ADVANCED,
                "OEM",
                "Bixby Voice assistant; disables Bixby button.",
            ),
            DebloatCatalogEntry("com.samsung.android.aremoji", DebloatTier.RECOMMENDED, "OEM", "AR Emoji stickers and avatar studio."),
            DebloatCatalogEntry(
                "com.samsung.android.game.gamehome",
                DebloatTier.RECOMMENDED,
                "OEM",
                "Samsung Gaming Hub promotional launcher.",
            ),
            DebloatCatalogEntry(
                "com.samsung.android.spay",
                DebloatTier.EXPERT,
                "OEM",
                "Samsung Wallet/Pay; breaks NFC card payments if removed.",
            ),
            DebloatCatalogEntry("com.miui.analytics", DebloatTier.RECOMMENDED, "OEM", "Xiaomi telemetry and analytics daemon."),
            DebloatCatalogEntry("com.miui.msa.global", DebloatTier.RECOMMENDED, "OEM", "MIUI System Ads recommendation service."),
            DebloatCatalogEntry("com.xiaomi.mipicks", DebloatTier.RECOMMENDED, "OEM", "GetApps alternative app store."),
            DebloatCatalogEntry("com.google.android.apps.tachyon", DebloatTier.RECOMMENDED, "Google", "Google Meet / Duo video calling."),
            DebloatCatalogEntry("com.google.android.apps.magazines", DebloatTier.RECOMMENDED, "Google", "Google News reader app."),
            DebloatCatalogEntry("com.google.android.videos", DebloatTier.RECOMMENDED, "Google", "Google TV / Play Movies."),
            DebloatCatalogEntry("com.google.android.youtube", DebloatTier.ADVANCED, "Google", "Official YouTube client."),
            DebloatCatalogEntry("com.google.android.gms", DebloatTier.CRITICAL, "System", "Core Google Play Services — hard-blocked."),
            DebloatCatalogEntry("com.android.systemui", DebloatTier.CRITICAL, "System", "Core system interface — hard-blocked."),
            DebloatCatalogEntry("com.android.settings", DebloatTier.CRITICAL, "System", "System Settings app — hard-blocked."),
            DebloatCatalogEntry("com.android.phone", DebloatTier.CRITICAL, "System", "Telephony stack — hard-blocked."),
        ).associateBy { it.packageName }

    fun lookup(packageName: String): DebloatCatalogEntry? = entries[packageName]

    fun allEntries(): List<DebloatCatalogEntry> = entries.values.toList()
}

/**
 * Builds immutable, policy-validated [ActionPlan] objects prior to showing inline coral confirmation.
 */
object ActionPlanBuilder {
    fun buildCleanPlan(
        title: String,
        candidates: List<CleanCandidate>,
        deleteMode: DeleteMode,
        policy: PathSafetyPolicy,
    ): ActionPlan {
        val selected = candidates.filter { it.isSelected && policy.evaluateDeletion(it.path).isAllowed }
        return ActionPlan(
            id = UUID.randomUUID().toString(),
            title = title,
            deleteMode = deleteMode,
            paths = selected.map { it.path }.toImmutableList(),
            totalBytes = selected.sumOf { it.sizeBytes },
            itemCount = selected.size,
        )
    }
}
