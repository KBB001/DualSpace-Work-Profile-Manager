package com.example.admin

import android.app.admin.DeviceAdminReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.MainActivity
import com.example.R

/**
 * Profile Owner receiver for the Second Space Managed Profile.
 * Activated automatically by the system after ACTION_PROVISION_MANAGED_PROFILE completes.
 */
class MyDeviceAdminReceiver : DeviceAdminReceiver() {

    override fun onProfileProvisioningComplete(context: Context, intent: Intent) {
        super.onProfileProvisioningComplete(context, intent)
        val dpm = getManager(context)
        val adminComponent = getComponentName(context)

        try {
            dpm.setProfileName(adminComponent, context.getString(R.string.app_name))
            dpm.setProfileEnabled(adminComponent)
        } catch (securityException: SecurityException) {
            Log.e(TAG, "Failed to finalize managed profile provisioning", securityException)
        }

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        context.startActivity(launchIntent)
    }

    override fun onEnabled(context: Context, intent: Intent) {
        super.onEnabled(context, intent)
        Log.i(TAG, "Second Space DeviceAdminReceiver enabled")
    }

    override fun onDisabled(context: Context, intent: Intent) {
        super.onDisabled(context, intent)
        Log.i(TAG, "Second Space DeviceAdminReceiver disabled")
    }

    companion object {
        private const val TAG = "MyDeviceAdminReceiver"

        fun getComponentName(context: Context): ComponentName {
            return ComponentName(context.applicationContext, MyDeviceAdminReceiver::class.java)
        }
    }
}
