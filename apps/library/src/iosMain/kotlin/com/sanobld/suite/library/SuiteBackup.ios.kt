package com.sanobld.suite.library

import androidx.compose.runtime.Composable

/** An iPhone app cannot read the data of the others: each app saves its own. */
@Composable
actual fun rememberSuiteBackup(done: (result: SuiteBackupResult?, problem: String?) -> Unit): SuiteBackupActions? = null
