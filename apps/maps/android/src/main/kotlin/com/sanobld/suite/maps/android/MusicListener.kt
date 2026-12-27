package com.sanobld.suite.maps.android

import android.service.notification.NotificationListenerService

/**
 * Android only tells an app what plays when it holds the access to notifications. This service is that key and
 * nothing else: it reads no notification. The person turns it on from the music buttons, or leaves it off.
 */
class MusicListener : NotificationListenerService()
