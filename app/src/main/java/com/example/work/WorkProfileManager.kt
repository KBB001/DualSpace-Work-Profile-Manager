package com.example.work

import android.app.admin.DevicePolicyManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.CrossProfileApps
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Process
import android.os.UserHandle
import android.os.UserManager
import com.example.MainActivity
import com.example.R
import com.example.admin.MyDeviceAdminReceiver

/**
 * Clean wrapper around DevicePolicyManager, LauncherApps, CrossProfileApps, and UserManager.
 */
class WorkProfileManager(private val context: Context) {

    private val appContext = context.applicationContext
    private val devicePolicyManager =
        appContext.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
    private val userManager =
        appContext.getSystemService(Context.USER_SERVICE) as UserManager
    private val launcherApps =
        appContext.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
    private val packageManager = appContext.packageManager
    private val adminComponent: ComponentName = MyDeviceAdminReceiver.getComponentName(appContext)

    private val crossProfileApps: CrossProfileApps?
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            appContext.getSystemService(CrossProfileApps::class.java)
        } else {
            null
        }

    fun detectProfileRole(): ProfileRole {
        if (devicePolicyManager.isProfileOwnerApp(appContext.packageName)) {
            return ProfileRole.WORK_PROFILE_OWNER
        }
        val hasSecondaryProfile = findSecondaryUserHandle() != null
        return if (hasSecondaryProfile) {
            ProfileRole.PERSONAL_WITH_WORK_PROFILE
        } else {
            ProfileRole.PERSONAL_NO_WORK_PROFILE
        }
    }

    fun isProvisioningSupported(): Boolean {
        val hasFeature = packageManager.hasSystemFeature(PackageManager.FEATURE_MANAGED_USERS)
        val allowed = try {
            devicePolicyManager.isProvisioningAllowed(
                DevicePolicyManager.ACTION_PROVISION_MANAGED_PROFILE
            )
        } catch (_: SecurityException) {
            false
        }
        return hasFeature && (allowed || detectProfileRole() != ProfileRole.PERSONAL_NO_WORK_PROFILE)
    }

    fun buildProvisionManagedProfileIntent(): Intent {
        return Intent(DevicePolicyManager.ACTION_PROVISION_MANAGED_PROFILE).apply {
            putExtra(
                DevicePolicyManager.EXTRA_PROVISIONING_DEVICE_ADMIN_COMPONENT_NAME,
                adminComponent,
            )
        }
    }

    fun loadSnapshot(): ProfileSnapshot {
        val role = detectProfileRole()
        val myHandle = Process.myUserHandle()
        val secondaryHandle = findSecondaryUserHandle()

        val mainHandle: UserHandle?
        val workHandle: UserHandle?

        when (role) {
            ProfileRole.WORK_PROFILE_OWNER -> {
                workHandle = myHandle
                mainHandle = secondaryHandle
            }
            ProfileRole.PERSONAL_WITH_WORK_PROFILE -> {
                mainHandle = myHandle
                workHandle = secondaryHandle
            }
            ProfileRole.PERSONAL_NO_WORK_PROFILE -> {
                mainHandle = myHandle
                workHandle = null
            }
        }

        val workActivities = workHandle?.let { safeGetActivityList(it) }.orEmpty()
        val workPackageSet = workActivities.map { it.applicationInfo.packageName }.toSet()

        val mainActivities = mainHandle?.let { safeGetActivityList(it) }.orEmpty()

        val mainApps = mainActivities
            .filter { it.applicationInfo.packageName != appContext.packageName }
            .distinctBy { it.applicationInfo.packageName }
            .map { info ->
                val pkg = info.applicationInfo.packageName
                InstalledApp(
                    label = info.label.toString(),
                    packageName = pkg,
                    icon = safeLoadIcon(info),
                    isFrozen = isPackageFrozen(pkg, info.applicationInfo, isWorkProfile = false),
                    isClonedInWork = pkg in workPackageSet,
                    isSystemApp = (info.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
                )
            }
            .sortedBy { it.label.lowercase() }

        val workApps = workActivities
            .filter { it.applicationInfo.packageName != appContext.packageName }
            .distinctBy { it.applicationInfo.packageName }
            .map { info ->
                val pkg = info.applicationInfo.packageName
                InstalledApp(
                    label = info.label.toString(),
                    packageName = pkg,
                    icon = safeLoadIcon(info),
                    isFrozen = isPackageFrozen(pkg, info.applicationInfo, isWorkProfile = true),
                    isClonedInWork = true,
                    isSystemApp = (info.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
                )
            }
            .sortedBy { it.label.lowercase() }

        val privacy = readPrivacySettings(role, workHandle)

        return ProfileSnapshot(
            role = role,
            isProvisioningSupported = isProvisioningSupported(),
            mainSpaceApps = mainApps,
            secondSpaceApps = workApps,
            privacySettings = privacy,
            canControlPolicies = role == ProfileRole.WORK_PROFILE_OWNER,
            canControlQuietMode = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && workHandle != null,
        )
    }

    fun openSecondSpaceSelf(): Result<Unit> {
        val targetHandle = findSecondaryUserHandle()
            ?: return Result.failure(
                IllegalStateException(appContext.getString(R.string.msg_profile_not_found))
            )

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val crossProfile = crossProfileApps
            if (crossProfile != null && targetHandle in crossProfile.targetUserProfiles) {
                return try {
                    crossProfile.startMainActivity(
                        ComponentName(appContext, MainActivity::class.java),
                        targetHandle,
                    )
                    Result.success(Unit)
                } catch (e: Exception) {
                    Result.failure(e)
                }
            }
        }

        val activityInfo = safeGetActivityList(targetHandle)
            .firstOrNull { it.applicationInfo.packageName == appContext.packageName }
            ?: return Result.failure(
                IllegalStateException(appContext.getString(R.string.msg_work_app_not_installed))
            )

        return try {
            launcherApps.startMainActivity(activityInfo.componentName, targetHandle, null, null)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun cloneAppIntoSecondSpace(packageName: String): Result<String> {
        // On Android 16+, silent cross-profile APK installs are restricted for non-system DPCs.
        // If running as Profile Owner and the package is a preloaded system app, enable it directly;
        // otherwise open the Play Store inside the Work Profile to complete installation safely.
        if (devicePolicyManager.isProfileOwnerApp(appContext.packageName)) {
            try {
                devicePolicyManager.enableSystemApp(adminComponent, packageName)
                return Result.success(appContext.getString(R.string.msg_enabled_system_app, packageName))
            } catch (_: IllegalArgumentException) {
                // Not a system app; fall through to Play Store install flow.
            } catch (_: SecurityException) {
                // Fall through to Play Store install flow.
            }
        }

        val marketIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("market://details?id=$packageName"),
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        return try {
            appContext.startActivity(marketIntent)
            Result.success(appContext.getString(R.string.msg_opened_play_store, packageName))
        } catch (_: ActivityNotFoundException) {
            val webIntent = Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://play.google.com/store/apps/details?id=$packageName"),
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                appContext.startActivity(webIntent)
                Result.success(appContext.getString(R.string.msg_opened_store_listing, packageName))
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
    }

    fun openApp(packageName: String, inSecondSpace: Boolean): Result<Unit> {
        val role = detectProfileRole()
        val targetHandle = when {
            inSecondSpace && role == ProfileRole.WORK_PROFILE_OWNER -> Process.myUserHandle()
            inSecondSpace -> findSecondaryUserHandle()
            role == ProfileRole.WORK_PROFILE_OWNER -> findSecondaryUserHandle()
            else -> Process.myUserHandle()
        } ?: return Result.failure(
            IllegalStateException(appContext.getString(R.string.msg_target_profile_unavailable))
        )

        val activityInfo = safeGetActivityList(targetHandle)
            .firstOrNull { it.applicationInfo.packageName == packageName }
            ?: return Result.failure(
                IllegalStateException(appContext.getString(R.string.msg_no_launchable_activity, packageName))
            )

        return try {
            launcherApps.startMainActivity(activityInfo.componentName, targetHandle, null, null)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun setAppFrozen(packageName: String, freeze: Boolean): Result<Unit> {
        if (!devicePolicyManager.isProfileOwnerApp(appContext.packageName)) {
            return Result.failure(
                IllegalStateException(appContext.getString(R.string.msg_freeze_requires_work_profile))
            )
        }
        return try {
            val failedPackages = devicePolicyManager.setPackagesSuspended(
                adminComponent,
                arrayOf(packageName),
                freeze,
            )
            if (failedPackages.contains(packageName)) {
                Result.failure(
                    IllegalStateException(
                        appContext.getString(R.string.msg_freeze_system_prevented, packageName)
                    )
                )
            } else {
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun uninstallApp(packageName: String): Result<Unit> {
        val uninstallIntent = Intent(
            Intent.ACTION_DELETE,
            Uri.parse("package:$packageName"),
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return try {
            appContext.startActivity(uninstallIntent)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun setDisallowCrossProfileCopyPaste(disallow: Boolean): Result<Unit> {
        if (!devicePolicyManager.isProfileOwnerApp(appContext.packageName)) {
            return Result.failure(
                IllegalStateException(appContext.getString(R.string.msg_policy_requires_second_space))
            )
        }
        return try {
            if (disallow) {
                devicePolicyManager.addUserRestriction(
                    adminComponent,
                    UserManager.DISALLOW_CROSS_PROFILE_COPY_PASTE,
                )
            } else {
                devicePolicyManager.clearUserRestriction(
                    adminComponent,
                    UserManager.DISALLOW_CROSS_PROFILE_COPY_PASTE,
                )
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun setCrossProfileCallerIdDisabled(disabled: Boolean): Result<Unit> {
        if (!devicePolicyManager.isProfileOwnerApp(appContext.packageName)) {
            return Result.failure(
                IllegalStateException(appContext.getString(R.string.msg_caller_id_requires_second_space))
            )
        }
        return try {
            devicePolicyManager.setCrossProfileCallerIdDisabled(adminComponent, disabled)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun setQuietModeEnabled(enabled: Boolean): Result<Unit> {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            return Result.failure(
                IllegalStateException(appContext.getString(R.string.msg_quiet_mode_api_required))
            )
        }
        val workHandle = when (detectProfileRole()) {
            ProfileRole.WORK_PROFILE_OWNER -> Process.myUserHandle()
            ProfileRole.PERSONAL_WITH_WORK_PROFILE -> findSecondaryUserHandle()
            ProfileRole.PERSONAL_NO_WORK_PROFILE -> null
        } ?: return Result.failure(
            IllegalStateException(appContext.getString(R.string.msg_quiet_mode_no_profile))
        )

        return try {
            val changed = userManager.requestQuietModeEnabled(enabled, workHandle)
            if (changed) {
                Result.success(Unit)
            } else {
                Result.failure(
                    IllegalStateException(
                        appContext.getString(R.string.msg_quiet_mode_requires_confirmation)
                    )
                )
            }
        } catch (e: SecurityException) {
            Result.failure(
                IllegalStateException(appContext.getString(R.string.msg_quiet_mode_denied), e)
            )
        }
    }

    fun destroySecondSpace(): Result<Unit> {
        if (!devicePolicyManager.isProfileOwnerApp(appContext.packageName)) {
            return Result.failure(
                IllegalStateException(appContext.getString(R.string.msg_wipe_requires_work_profile))
            )
        }
        return try {
            devicePolicyManager.wipeData(0)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun readPrivacySettings(role: ProfileRole, workHandle: UserHandle?): PrivacySettings {
        val disallowCopyPaste = if (role == ProfileRole.WORK_PROFILE_OWNER) {
            try {
                devicePolicyManager.getUserRestrictions(adminComponent)
                    .getBoolean(UserManager.DISALLOW_CROSS_PROFILE_COPY_PASTE, false)
            } catch (_: SecurityException) {
                false
            }
        } else {
            false
        }

        val disallowCallerId = if (role == ProfileRole.WORK_PROFILE_OWNER) {
            try {
                devicePolicyManager.getCrossProfileCallerIdDisabled(adminComponent)
            } catch (_: SecurityException) {
                false
            }
        } else {
            false
        }

        val quietMode = if (workHandle != null) {
            try {
                userManager.isQuietModeEnabled(workHandle)
            } catch (_: Exception) {
                false
            }
        } else {
            false
        }

        return PrivacySettings(
            disallowCrossProfileCopyPaste = disallowCopyPaste,
            disallowCrossProfileCallerId = disallowCallerId,
            quietModeEnabled = quietMode,
        )
    }

    private fun findSecondaryUserHandle(): UserHandle? {
        val myHandle = Process.myUserHandle()
        val profiles = try {
            userManager.userProfiles
        } catch (_: SecurityException) {
            emptyList()
        }
        val fromUserManager = profiles.firstOrNull { it != myHandle }
        if (fromUserManager != null) return fromUserManager

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val fromCrossProfile = try {
                crossProfileApps?.targetUserProfiles?.firstOrNull()
            } catch (_: SecurityException) {
                null
            }
            if (fromCrossProfile != null) return fromCrossProfile
        }
        return null
    }

    private fun safeGetActivityList(userHandle: UserHandle): List<LauncherActivityInfo> {
        return try {
            launcherApps.getActivityList(null, userHandle)
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun safeLoadIcon(info: LauncherActivityInfo): Drawable? {
        return try {
            info.getBadgedIcon(0)
        } catch (_: Exception) {
            try {
                info.getIcon(0)
            } catch (_: Exception) {
                null
            }
        }
    }

    private fun isPackageFrozen(
        packageName: String,
        applicationInfo: ApplicationInfo,
        isWorkProfile: Boolean,
    ): Boolean {
        if (isWorkProfile && devicePolicyManager.isProfileOwnerApp(appContext.packageName)) {
            try {
                if (devicePolicyManager.isPackageSuspended(adminComponent, packageName)) {
                    return true
                }
            } catch (_: Exception) {
                // Fall back to ApplicationInfo flags
            }
        }
        return (applicationInfo.flags and ApplicationInfo.FLAG_SUSPENDED) != 0
    }
}
