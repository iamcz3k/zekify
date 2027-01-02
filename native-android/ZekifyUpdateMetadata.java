package com.v3x.zekify;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Release metadata parsing shared by the updater and its JVM tests. */
final class ZekifyUpdateMetadata {
    private static final Pattern BUILD_CODE = Pattern.compile(
        "(?im)^\\s*(?:[-*•]\\s*)?(?:build\\s*code|version\\s*code)\\s*:\\s*(\\d+)\\s*\\.?\\s*$");

    private ZekifyUpdateMetadata() {}

    static String normalizeTag(String tag) {
        if (tag == null) return "";
        String value = tag.trim();
        if (value.startsWith("v") || value.startsWith("V")) value = value.substring(1);
        return value;
    }

    static long parseBuildCode(String notes) {
        if (notes == null) return 0L;
        Matcher matcher = BUILD_CODE.matcher(notes);
        if (!matcher.find()) return 0L;
        try { return Long.parseLong(matcher.group(1)); }
        catch (NumberFormatException ignored) { return 0L; }
    }

    static boolean isAlpha(String tag, String name, boolean prerelease) {
        if (prerelease) return true;
        String value = ((tag == null ? "" : tag) + " " + (name == null ? "" : name))
            .toLowerCase(Locale.ROOT);
        return value.matches("(?s).*?(?:[- .](?:alpha|beta|rc)(?:[- .]?[0-9]+)?|preview).*?");
    }

    static int compareVersions(String left, String right) {
        String a = left == null ? "" : normalizeTag(left).split("\\+", 2)[0];
        String b = right == null ? "" : normalizeTag(right).split("\\+", 2)[0];
        String[] aParts = a.split("-", 2);
        String[] bParts = b.split("-", 2);
        String[] an = aParts[0].split("\\.");
        String[] bn = bParts[0].split("\\.");
        for (int i = 0; i < Math.max(an.length, bn.length); i++) {
            long x = i < an.length ? numeric(an[i]) : 0L;
            long y = i < bn.length ? numeric(bn[i]) : 0L;
            if (x != y) return Long.compare(x, y);
        }
        boolean aPre = aParts.length > 1 && !aParts[1].isEmpty();
        boolean bPre = bParts.length > 1 && !bParts[1].isEmpty();
        if (aPre != bPre) return aPre ? -1 : 1;
        if (!aPre) return 0;
        return aParts[1].compareToIgnoreCase(bParts[1]);
    }

    private static long numeric(String value) {
        try { return Long.parseLong(value.replaceAll("[^0-9].*$", "")); }
        catch (Exception ignored) { return 0L; }
    }

    static boolean isNewer(String candidateVersion, long candidateCode, String installedVersion, long installedCode) {
        return candidateCode > 0L && installedCode > 0L
            ? candidateCode > installedCode
            : compareVersions(candidateVersion, installedVersion) > 0;
    }

    static boolean channelEligible(boolean installedAlpha, boolean candidateAlpha) {
        return installedAlpha || !candidateAlpha;
    }

    static String expectedApkName(String prefix, String tag) {
        return (prefix == null ? "zekify-" : prefix)
            + "v" + normalizeTag(tag).toLowerCase(Locale.ROOT) + ".apk";
    }
}
