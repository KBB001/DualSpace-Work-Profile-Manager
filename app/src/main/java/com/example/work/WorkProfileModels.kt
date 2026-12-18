package com.example.work

import android.graphics.drawable.Drawable

enum class SpaceTab {
    MAIN_SPACE,
    SECOND_SPACE,
}

enum class ProfileRole {
    /** App is in Personal Profile and no Work Profile exists yet. */
    PERSONAL_NO_WORK_PROFILE,

    /** App is in Personal Profile and a Work Profile already exists on the device. */
    PERSONAL_WITH_WORK_PROFILE,

    /** App is running inside the Work Profile with active Profile Owner privileges. */
    WORK_PROFILE_OWNER,
}

data class InstalledApp(
    val label: String,
    val packageName: String,
    val icon: Drawable?,
    val isFrozen: Boolean,
    val isClonedInWork: Boolean,
    val isSystemApp: Boolean,
)

data class PrivacySettings(
    val disallowCrossProfileCopyPaste: Boolean = false,
    val disallowCrossProfileCallerId: Boolean = false,
    val quietModeEnabled: Boolean = false,
)

data class ProfileSnapshot(
    val role: ProfileRole,
    val isProvisioningSupported: Boolean,
    val mainSpaceApps: List<InstalledApp>,
    val secondSpaceApps: List<InstalledApp>,
    val privacySettings: PrivacySettings,
    val canControlPolicies: Boolean,
    val canControlQuietMode: Boolean,
)
