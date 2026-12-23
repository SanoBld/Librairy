package com.sanobld.suite.core

import kotlinx.coroutines.CoroutineDispatcher

/** Dispatcher for disk work. Android and desktop use the IO pool, iOS uses the default pool. */
expect val IoDispatcher: CoroutineDispatcher
