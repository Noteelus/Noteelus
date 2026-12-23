package com.melanoxy.noteelus.data.update

/** Parsed semantic version (e.g. `1.0.70`, `v1.1.0-beta.1`) for numeric ordering. */
data class SemVer(
    val major: Int,
    val minor: Int,
    val patch: Int,
    val preRelease: String? = null,
) : Comparable<SemVer> {

    override fun compareTo(other: SemVer): Int {
        if (major != other.major) return major.compareTo(other.major)
        if (minor != other.minor) return minor.compareTo(other.minor)
        if (patch != other.patch) return patch.compareTo(other.patch)
        if (preRelease == other.preRelease) return 0
        if (preRelease == null) return 1
        if (other.preRelease == null) return -1
        return comparePreRelease(preRelease, other.preRelease)
    }
}

private fun comparePreRelease(a: String, b: String): Int {
    val partsA = a.split('.')
    val partsB = b.split('.')
    val count = minOf(partsA.size, partsB.size)
    for (i in 0 until count) {
        val segA = partsA[i]
        val segB = partsB[i]
        val numA = segA.toIntOrNull()
        val numB = segB.toIntOrNull()
        val cmp = when {
            numA != null && numB != null -> numA.compareTo(numB)
            numA != null -> -1
            numB != null -> 1
            else -> segA.compareTo(segB)
        }
        if (cmp != 0) return cmp
    }
    return partsA.size.compareTo(partsB.size)
}

/** Parses `X.Y` or `X.Y.Z` (with optional leading `v`, `-prerelease`, `+build`). Returns null if invalid. */
fun parseSemVer(raw: String): SemVer? {
    val trimmed = raw.trim().removePrefix("v").removePrefix("V")
    if (trimmed.isEmpty()) return null
    val buildMeta = trimmed.substringAfter('+', missingDelimiterValue = "")
    if (buildMeta.isNotEmpty() && !SEMVER_META_REGEX.matches(buildMeta)) return null
    val withoutBuild = trimmed.substringBefore('+')
    val dashIndex = withoutBuild.indexOf('-')
    val core = if (dashIndex >= 0) withoutBuild.substring(0, dashIndex) else withoutBuild
    val preRelease = if (dashIndex >= 0) {
        withoutBuild.substring(dashIndex + 1).takeIf { it.isNotEmpty() && SEMVER_META_REGEX.matches(it) } ?: return null
    } else {
        null
    }
    val segments = core.split('.')
    if (segments.size !in 2..3) return null
    val major = segments[0].toIntOrNull()?.takeIf { it >= 0 } ?: return null
    val minor = segments[1].toIntOrNull()?.takeIf { it >= 0 } ?: return null
    val patch = if (segments.size == 3) {
        segments[2].toIntOrNull()?.takeIf { it >= 0 } ?: return null
    } else {
        0
    }
    return SemVer(major, minor, patch, preRelease)
}

/** True when [candidate] parses cleanly and is strictly newer than [current]. */
fun isNewerVersion(candidate: String, current: String): Boolean {
    val candidateVer = parseSemVer(candidate) ?: return false
    val currentVer = parseSemVer(current) ?: return false
    return candidateVer > currentVer
}

private val SEMVER_META_REGEX = Regex("^[0-9A-Za-z.-]+$")
