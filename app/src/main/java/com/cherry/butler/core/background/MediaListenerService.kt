package com.cherry.butler.core.background

import android.service.notification.NotificationListenerService

/**
 * Android hands out the list of media sessions only to an app with an enabled notification
 * listener. This one is that key and nothing more: it reads no notifications.
 */
class MediaListenerService : NotificationListenerService()
