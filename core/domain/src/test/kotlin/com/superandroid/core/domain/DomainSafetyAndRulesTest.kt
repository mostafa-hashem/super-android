package com.superandroid.core.domain

import com.superandroid.core.domain.model.ApkStatus
import com.superandroid.core.domain.model.CleanCategory
import com.superandroid.core.domain.model.DeleteMode
import com.superandroid.core.domain.model.SafetyTag
import com.superandroid.core.domain.safety.PackageSafetyPolicy
import com.superandroid.core.domain.safety.PathSafetyPolicy
import com.superandroid.core.domain.usecase.ActionPlanBuilder
import com.superandroid.core.domain.usecase.ApkClassifier
import com.superandroid.core.domain.usecase.CorpseMatcher
import com.superandroid.core.domain.usecase.DebloaterCatalog
import com.superandroid.core.domain.usecase.DuplicateArchiveMatcher
import com.superandroid.core.domain.usecase.DuplicatePipeline
import com.superandroid.core.domain.usecase.MessengerRulesEngine
import com.superandroid.core.domain.usecase.PerceptualPhotoComparator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DomainSafetyAndRulesTest {
    private val pathPolicy =
        PathSafetyPolicy(
            selfVaultDir = "/storage/emulated/0/Android/data/com.superandroid/files/vault",
            selfBackupDir = "/storage/emulated/0/Download/SuperAndroid/Backups",
        )
    private val packagePolicy = PackageSafetyPolicy(selfPackageName = "com.superandroid")

    @Test
    fun pathPolicyBlocksOsPartitionsAndRootFolders() {
        assertFalse(pathPolicy.evaluateDeletion("/system/app/Foo.apk").isAllowed)
        assertFalse(pathPolicy.evaluateDeletion("/vendor/lib64/bar.so").isAllowed)
        assertFalse(pathPolicy.evaluateDeletion("/data/system/packages.xml").isAllowed)
        assertFalse(pathPolicy.evaluateDeletion("/sdcard/DCIM").isAllowed)
        assertFalse(pathPolicy.evaluateDeletion("/storage/emulated/0/DCIM/Camera").isAllowed)
        assertFalse(pathPolicy.evaluateDeletion("/storage/emulated/0/Android/data").isAllowed)
        assertFalse(pathPolicy.evaluateDeletion("/storage/emulated/0/../system/build.prop").isAllowed)
        assertFalse(pathPolicy.evaluateDeletion("/storage/emulated/0/Download/temp.log", isSymlink = true).isAllowed)
    }

    @Test
    fun pathPolicyBlocksEncryptedMessengerDbsAndSelfDirs() {
        assertFalse(pathPolicy.evaluateDeletion("/storage/emulated/0/WhatsApp/Databases/msgstore.db.crypt14").isAllowed)
        assertFalse(pathPolicy.evaluateDeletion("/storage/emulated/0/WhatsApp/Databases/msgstore.db.crypt15").isAllowed)
        assertFalse(pathPolicy.evaluateDeletion("/storage/emulated/0/WhatsApp/Databases/wa.db").isAllowed)
        assertFalse(pathPolicy.evaluateDeletion("/storage/emulated/0/Signal/signal.db").isAllowed)
        assertFalse(pathPolicy.evaluateDeletion("/storage/emulated/0/Android/data/com.superandroid/files/vault/abc").isAllowed)
        assertFalse(pathPolicy.evaluateDeletion("/storage/emulated/0/Download/SuperAndroid/Backups/app.apk").isAllowed)
        assertTrue(pathPolicy.evaluateDeletion("/storage/emulated/0/Download/crash.log").isAllowed)
    }

    @Test
    fun pathPolicyCanonicalizesSdcardAlias() {
        assertEquals("/storage/emulated/0/Download", pathPolicy.canonicalize("/sdcard//Download/"))
        assertEquals("/storage/emulated/0", pathPolicy.canonicalize("/storage/self/primary/"))
    }

    @Test
    fun packagePolicyEnforcesHardBlockedDynamicAndRegexRules() {
        assertFalse(packagePolicy.evaluateModification("com.android.systemui").isAllowed)
        assertFalse(packagePolicy.evaluateModification("com.superandroid").isAllowed)
        assertFalse(packagePolicy.evaluateModification("bad;rm -rf /").isAllowed)
        assertFalse(
            packagePolicy.evaluateModification(
                "com.example.launcher",
                dynamicProtectedPackages = setOf("com.example.launcher"),
            ).isAllowed,
        )
        assertTrue(packagePolicy.evaluateModification("com.example.bloat").isAllowed)
    }

    @Test
    fun corpseMatcherRespectsWorkAndDualProfileApps() {
        val folders =
            listOf(
                CorpseMatcher.FolderEntry("/storage/emulated/0/Android/data/com.dual.app", "com.dual.app", 10_000, 0, true),
                CorpseMatcher.FolderEntry("/storage/emulated/0/Android/data/com.gone.app", "com.gone.app", 20_000, 0, true),
            )
        val result =
            CorpseMatcher.findCorpseCandidates(
                discoveredFolders = folders,
                installedPackagesAllProfiles = setOf("com.dual.app"),
            )
        assertEquals(1, result.size)
        assertEquals("com.gone.app", result.first().packageName)
        assertEquals(SafetyTag.SAFE, result.first().safetyTag)
        assertTrue(result.first().defaultSelected)
    }

    @Test
    fun duplicatePipelineAndKeepOneInvariant() {
        val files =
            listOf(
                DuplicatePipeline.FileDescriptor("/storage/emulated/0/DCIM/a.jpg", "a.jpg", 1024, 100),
                DuplicatePipeline.FileDescriptor("/storage/emulated/0/Download/a_copy.jpg", "a_copy.jpg", 1024, 200),
            )
        val groups =
            DuplicatePipeline.detectExactDuplicates(
                files = files,
                partialHasher = { "partial_same" },
                fullHasher = { "full_same" },
            )
        assertEquals(1, groups.size)
        val group = groups.first()
        assertEquals("a.jpg", group.files.first().displayName)
        assertTrue(group.files.first().keepByDefault)
        assertFalse(group.files.any { it.defaultSelected })

        val oneSelected = group.files.mapIndexed { idx, c -> if (idx == 1) c.copy(isSelected = true) else c }
        assertFalse(DuplicatePipeline.canToggleSelection(oneSelected, group.files[0].id, true))
        assertTrue(DuplicatePipeline.canToggleSelection(oneSelected, group.files[1].id, false))
    }

    @Test
    fun apkClassifierTagsEveryStatusAndKeepsOptIn() {
        val installed = mapOf("com.app.test" to ApkClassifier.InstalledVersion(10L, "sig"))
        val older =
            ApkClassifier.classify(
                ApkClassifier.DiscoveredApk("/a.apk", "a.apk", 100, 0, "com.app.test", 8L, "sig", false),
                installed,
            )
        val newer =
            ApkClassifier.classify(
                ApkClassifier.DiscoveredApk("/b.apk", "b.apk", 100, 0, "com.app.test", 12L, "sig", false),
                installed,
            )
        val corrupt =
            ApkClassifier.classify(
                ApkClassifier.DiscoveredApk("/c.apk", "c.apk", 100, 0, null, null, null, true),
                installed,
            )
        assertEquals(ApkStatus.OLDER_VERSION, older.apkStatus)
        assertEquals(ApkStatus.NEWER_OR_BACKUP, newer.apkStatus)
        assertEquals(ApkStatus.CORRUPTED, corrupt.apkStatus)
        assertFalse(older.defaultSelected)
        assertFalse(newer.defaultSelected)
    }

    @Test
    fun messengerEngineSplitsCacheMediaAndBlocksDb() {
        assertNull(
            MessengerRulesEngine.classifyPath(
                "/storage/emulated/0/Android/media/com.whatsapp/WhatsApp/Databases/msgstore.db.crypt15",
                1000,
                0,
                "msgstore.db.crypt15",
            ),
        )
        val cache =
            MessengerRulesEngine.classifyPath(
                "/storage/emulated/0/Android/media/com.whatsapp/WhatsApp/Media/.Statuses/status.jpg",
                500,
                0,
                "status.jpg",
            )
        val sent =
            MessengerRulesEngine.classifyPath(
                "/storage/emulated/0/Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/Sent/img.jpg",
                1500,
                0,
                "img.jpg",
            )
        assertNotNull(cache)
        assertEquals(CleanCategory.MESSENGER_CACHE, cache?.category)
        assertTrue(cache?.defaultSelected == true)
        assertNotNull(sent)
        assertEquals(CleanCategory.MESSENGER_MEDIA, sent?.category)
        assertFalse(sent?.defaultSelected == true)
    }

    @Test
    fun archiveMatcherAndPerceptualHashAndActionPlan() {
        val matches =
            DuplicateArchiveMatcher.findExtractedArchives(
                archives = listOf(DuplicateArchiveMatcher.ArchiveEntry("/dl/pack.zip", "/dl", "pack.zip", 1000, 0)),
                siblingFolders = mapOf("/dl/pack" to 1200L),
            )
        assertEquals(1, matches.size)
        assertFalse(matches.first().defaultSelected)

        val imgA = IntArray(72) { it % 9 }
        val imgB = IntArray(72) { 9 - (it % 9) }
        val hA = PerceptualPhotoComparator.computeDHash(imgA)
        val hB = PerceptualPhotoComparator.computeDHash(imgB)
        assertTrue(PerceptualPhotoComparator.hammingDistance(hA, hB) > 32)
        assertEquals(com.superandroid.core.domain.model.DebloatTier.CRITICAL, DebloaterCatalog.lookup("com.android.systemui")?.tier)

        val plan =
            ActionPlanBuilder.buildCleanPlan(
                title = "Test",
                candidates =
                    listOf(
                        matches.first().copy(isSelected = true, path = "/storage/emulated/0/Download/ok.log"),
                        matches.first().copy(isSelected = true, path = "/system/bad.log"),
                    ),
                deleteMode = DeleteMode.QUARANTINE_TRASH,
                policy = pathPolicy,
            )
        assertEquals(1, plan.itemCount)
    }
}
