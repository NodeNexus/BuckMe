package com.example.buckme

import android.content.Context

/**
 * Where BuckMe looks for new versions: the update.json attached to the latest GitHub
 * release of NodeNexus/BuckMe (the repository must be public; see README).
 */
const val BUCKME_UPDATE_URL = "https://github.com/NodeNexus/BuckMe/releases/latest/download/update.json"

fun buckMeUpdater(context: Context): ApkUpdater = ApkUpdater.get(context, BUCKME_UPDATE_URL)
