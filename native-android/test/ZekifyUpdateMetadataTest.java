package com.v3x.zekify;

import org.junit.Test;
import static org.junit.Assert.*;

public class ZekifyUpdateMetadataTest {
    @Test public void parsesBulletPrefixedBuildCode() {
        assertEquals(400L, ZekifyUpdateMetadata.parseBuildCode("- Build code: 400."));
        assertEquals(395L, ZekifyUpdateMetadata.parseBuildCode("* Version code: 395"));
        assertEquals(0L, ZekifyUpdateMetadata.parseBuildCode("No build metadata"));
    }

    @Test public void identifiesAlphaEvenWhenGithubFlagIsFalse() {
        assertTrue(ZekifyUpdateMetadata.isAlpha("v3.8.9-alpha", "Zekify TV v3.8.9 Alpha", false));
        assertTrue(ZekifyUpdateMetadata.isAlpha("v3.9.0", "Zekify TV", true));
        assertFalse(ZekifyUpdateMetadata.isAlpha("v3.9.1", "Zekify TV v3.9.1", false));
    }

    @Test public void comparesStableAndPrereleaseVersions() {
        assertTrue(ZekifyUpdateMetadata.compareVersions("3.9.1", "3.8.9-alpha") > 0);
        assertTrue(ZekifyUpdateMetadata.compareVersions("3.9.1", "3.9.1-alpha") > 0);
        assertEquals(0, ZekifyUpdateMetadata.compareVersions("v3.9.1", "3.9.1"));
        assertTrue(ZekifyUpdateMetadata.compareVersions("3.8.9-alpha.2", "3.8.9-alpha.1") > 0);
    }

    @Test public void legacyAlphaBuildCanGraduateToNewerStableBuild() {
        assertTrue(ZekifyUpdateMetadata.isNewer("3.9.1", 400L, "3.8.9-alpha", 395L));
        assertFalse(ZekifyUpdateMetadata.isNewer("3.8.9-alpha", 395L, "3.9.1", 400L));
        assertTrue(ZekifyUpdateMetadata.channelEligible(true, false));
        assertTrue(ZekifyUpdateMetadata.channelEligible(true, true));
        assertFalse(ZekifyUpdateMetadata.channelEligible(false, true));
    }

    @Test public void constructsCorrectAssetNamesFromTags() {
        assertEquals("zekify-v3.9.1.apk", ZekifyUpdateMetadata.expectedApkName("zekify-", "v3.9.1"));
        assertEquals("zekify-tv-v3.8.9-alpha.apk", ZekifyUpdateMetadata.expectedApkName("zekify-tv-", "v3.8.9-alpha"));
    }
}
