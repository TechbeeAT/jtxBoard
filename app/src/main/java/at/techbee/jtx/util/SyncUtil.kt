/*
 * Copyright (c) Techbee e.U.
 * All rights reserved. This program and the accompanying materials
 * are made available under the terms of the GNU Public License v3.0
 * which accompanies this distribution, and is available at
 * http://www.gnu.org/licenses/gpl.html
 */

package at.techbee.jtx.util

import android.accounts.Account
import android.accounts.AccountManager
import android.content.ActivityNotFoundException
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.Intent.FLAG_ACTIVITY_NEW_TASK
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.core.net.toUri
import at.techbee.jtx.BuildConfig
import at.techbee.jtx.R
import at.techbee.jtx.SYNC_PROVIDER_AUTHORITY
import at.techbee.jtx.contract.JtxContract
import at.techbee.jtx.database.ICalCollection
import at.techbee.jtx.database.ICalCollection.Factory.LOCAL_ACCOUNT_TYPE

const val TAG = "SyncUtil"

class SyncUtil {

    companion object {

        /**
         * @param [accounts] for which the sync should be checked
         * @return true if a sync is running for the jtx Sync Provider Authority for any of the given accounts
         */
        fun isJtxSyncRunningFor(accounts: Set<Account>): Boolean {
            return accounts.any { ContentResolver.isSyncActive(it, SYNC_PROVIDER_AUTHORITY) }
        }

        /**
         * Immediately starts Sync for the given account
         * @param [accounts] that should be synced
         */
        fun syncAccounts(accounts: Set<Account>) {
            accounts.forEach { account ->
                val extras = Bundle(2)
                extras.putBoolean(ContentResolver.SYNC_EXTRAS_MANUAL, true)        // manual sync
                extras.putBoolean(ContentResolver.SYNC_EXTRAS_EXPEDITED, true)     // run immediately (don't queue)
                ContentResolver.requestSync(account, SYNC_PROVIDER_AUTHORITY, extras)
            }
        }


        /**
         * Retrieves a list of all collections that have an account that cannot be found in the account manager anymore
         *
         * @param collections The list of collections to check.
         * @param context The application context.
         * @return A list of obsolete collections
         */
        fun getObsoleteCollections(collections: List<ICalCollection>, context: Context): List<ICalCollection> {

            val foundAccounts = mutableSetOf<Account>()
            collections.map { it.accountType }.distinct().forEach { accountType ->
                if(accountType == LOCAL_ACCOUNT_TYPE)
                    return@forEach
                val account = AccountManager.get(context).getAccountsByType(accountType)
                foundAccounts.addAll(account)
            }
            val obsoleteCollections = mutableListOf<ICalCollection>()
            collections.forEach { collection ->
                if(!foundAccounts.contains(collection.getAccount()) && collection.accountType != LOCAL_ACCOUNT_TYPE)
                    obsoleteCollections.add(collection)
            }
            return obsoleteCollections
        }

        fun showSyncRequestedToast(context: Context) = Toast.makeText(context, context.getString(R.string.toast_sync_requested), Toast.LENGTH_SHORT).show()

        /**
         * @return true if a known sync app found
         */
        fun availableSyncApps(context: Context): List<SyncApp> {
            val availableSyncApps = mutableListOf<SyncApp>()
            SyncApp.entries.forEach { syncApp ->
                try {
                    if(context.packageManager?.getPackageInfoCompat(syncApp.packageName, 0) != null)
                        availableSyncApps.add(syncApp)
                } catch (_: PackageManager.NameNotFoundException) {
                    Log.d("SyncAppNotFound", "NameNotFoundException for ${syncApp.packageName}")
                }
            }
            return availableSyncApps
        }


        /**
         * @return true if [syncApp] was found and the known minVersion is compatible/includes jtx Board sync through the packageManager, else false
         */
        fun isSyncAppCompatible(syncApp: SyncApp, context: Context): Boolean {
            try {
                val syncAppInfo = context.packageManager?.getPackageInfoCompat(syncApp.packageName, 0) ?: return false
                return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    syncAppInfo.longVersionCode >= syncApp.minVersionCode
                } else {
                    @Suppress("DEPRECATION")
                    syncAppInfo.versionCode >= syncApp.minVersionCode
                }
            } catch (_: PackageManager.NameNotFoundException) {
                return false
            }
        }


        /**
         * Starts an intent to open DAVx5 Login Activity (to add a new account)
         */
        fun openSyncAppLoginActivity(syncApp: SyncApp, context: Context?) {
            if(context == null)
                return

            val intent = Intent(Intent.ACTION_MAIN)
            intent.setClassName(syncApp.packageName,"${syncApp.activityBaseClass}.ui.setup.LoginActivity")
            try {
                context.startActivity(intent)
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(context, context.getString(R.string.sync_toast_intent_open_sync_app_failed, syncApp.appName), Toast.LENGTH_LONG).show()
                Log.w("SyncFragment", "${syncApp.appName} should be there but opening the Activity failed. \n$e")
            }
        }


        /**
         * Starts an intent to open the known sync apps Accounts Activity (to add a new account)
         */
        fun openSyncAppAccountsActivity(syncApp: SyncApp, context: Context?) {
            if(context == null)
                return

            val intent = Intent(Intent.ACTION_MAIN)
            intent.setClassName(syncApp.packageName,"${syncApp.activityBaseClass}.ui.AccountsActivity")
            intent.addFlags(FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(intent)
            } catch (e: ActivityNotFoundException) {
                Toast.makeText(context, context.getString(R.string.sync_toast_intent_open_sync_app_failed, syncApp.appName), Toast.LENGTH_LONG).show()
                Log.w(TAG, "${syncApp.appName} should be there but opening the Activity failed. \n$e")
            }
        }

        /**
         * Starts an intent to open DAVx5 Accounts Activity (to add a new account)
         */
        fun openSyncAppAccountActivity(syncApp: SyncApp, account: Account, context: Context?) {
            if(context == null)
                return

            // open davx5
            val intent = Intent(Intent.ACTION_MAIN)
            intent.setClassName(syncApp.packageName,"${syncApp.activityBaseClass}.ui.account.AccountActivity")
            intent.addFlags(FLAG_ACTIVITY_NEW_TASK)
            intent.putExtra("account", account)

            if(intent.resolveActivity(context.packageManager) != null) {
                try {
                    context.startActivity(intent)
                } catch (e: ActivityNotFoundException) {
                    Toast.makeText(context, context.getString(R.string.sync_toast_intent_open_sync_app_failed, syncApp.appName), Toast.LENGTH_LONG).show()
                    Log.w(TAG, "${syncApp.appName} should be there but opening the Activity failed. \n${e.stackTraceToString()}")
                } catch (e: SecurityException) {
                    Toast.makeText(context, context.getString(R.string.sync_toast_intent_open_sync_app_failed, syncApp.appName), Toast.LENGTH_LONG).show()
                    Log.w(TAG, "${syncApp.appName} is old, AccountActivity is not exposed yet. \n${e.stackTraceToString()}")
                }
            } else {
                openSyncAppAccountsActivity(syncApp, context)
            }
        }


        fun notifyContentObservers(context: Context?) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                context?.contentResolver?.notifyChange(JtxContract.JtxICalObject.CONTENT_URI, null, ContentResolver.NOTIFY_SYNC_TO_NETWORK)
            } else {
                @Suppress("DEPRECATION")
                context?.contentResolver?.notifyChange(JtxContract.JtxICalObject.CONTENT_URI, null, true)
            }
        }

        fun openSyncAppInStore(syncApp: SyncApp, context: Context?) {
            try {
                context?.startActivity(Intent(Intent.ACTION_VIEW,
                    "market://details?id=${syncApp.packageName}&referrer=${Uri.encode("utm_source=" + BuildConfig.APPLICATION_ID)}".toUri()))
            } catch (_: ActivityNotFoundException) {
                context?.startActivity(Intent(Intent.ACTION_VIEW,
                    "https://play.google.com/store/apps/details?id=${syncApp.packageName}&referrer=${Uri.encode("utm_source=" + BuildConfig.APPLICATION_ID)}".toUri()))
            }
        }
    }
}

enum class SyncApp(
    val appName: String,
    @DrawableRes val logoRes:  Int,
    @StringRes val infoText: Int,
    val packageName: String,
    val accountType: String,
    val activityBaseClass: String,
    val minVersionCode: Long,
    val minVersionName: String,
    val websiteURL: String,
    val setupURL: String
) {
    DAVX5(
        "DAVx⁵",
        R.drawable.logo_davx5,
        R.string.sync_basic_info,
        "at.bitfire.davdroid",
        "bitfire.at.davdroid",
        "at.bitfire.davdroid",
        403030000L,
        "4.3.3",
    "https://www.davx5.com/",
        "https://jtx.techbee.at/sync-with-davx5"
    ),
    KSYNC(
        "kSync",
        R.drawable.logo_ksync,
        R.string.sync_ksync_basic_info,
        "com.infomaniak.sync",
        "infomaniak.com.sync",
        "at.bitfire.davdroid",
        403030000L,
        "4.3.3",
        "https://www.infomaniak.com/goto/en/home?utm_term=643c252cecbd9",
        "https://www.infomaniak.com/en/support/faq/2302/quickstart-guide-ksync-for-android"
    ),
    MANAGEDDAVX5(
        "Managed DAVx⁵",
        R.drawable.logo_manageddavx5,
        R.string.sync_manageddavx5_basic_info,
        "com.davdroid.managed",
        "com.davdroid",
        "at.bitfire.davdroid",
        403030000L,
        "4.3.3",
        "https://www.davx5.com/organizations/managed-davx5",
        "https://www.davx5.com/organizations/deployment"
    ),
    DAVX5SELECT(
        "DAVx⁵ Select",
        R.drawable.logo_davx5,
        R.string.sync_davx5select_basic_info,
        "com.davx5.select",
        "com.davx5.select",
        "at.bitfire.davdroid",
        1L,     // DAVx⁵ Select was released long after jtx Board support (DAVx⁵ 4.3.3), every version is compatible
        "1.0",
        "https://www.davx5.com/",
        "https://jtx.techbee.at/sync-with-davx5"
    );

    companion object {
        fun fromAccountType(accountType: String?): SyncApp? {
            return entries.firstOrNull { it.accountType == accountType }
        }
    }
}