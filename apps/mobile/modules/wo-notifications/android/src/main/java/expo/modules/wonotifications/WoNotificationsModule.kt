package expo.modules.wonotifications

import android.app.NotificationManager
import android.os.Build
import expo.modules.kotlin.exception.Exceptions
import expo.modules.kotlin.modules.Module
import expo.modules.kotlin.modules.ModuleDefinition

/** Hai việc RN Firebase không có: xóa thông báo đã hiện của app, và biết người dùng có tắt riêng một kênh không */
class WoNotificationsModule : Module() {
  private val manager
    get() = (appContext.reactContext ?: throw Exceptions.ReactContextLost()).getSystemService(NotificationManager::class.java)

  override fun definition() = ModuleDefinition {
    Name("WoNotifications")

    Function("cancelAll") {
      manager.cancelAll()
    }

    // Trước Android 8 không có kênh; kênh chưa tạo thì chưa ai tắt
    Function("channelEnabled") { id: String ->
      Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
        manager.getNotificationChannel(id)?.importance != NotificationManager.IMPORTANCE_NONE
    }
  }
}
