package com.example.schedule

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.R
import com.example.data.Conversation
import com.example.data.LinkoChatRepository
import com.example.data.LinkoRepository
import com.example.data.UserProfile
import com.example.notifications.LinkoNotificationHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

class LinkoScheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        val itemId = intent.getStringExtra(LinkoScheduleAlarm.EXTRA_ITEM_ID) ?: return
        val uidExtra = intent.getStringExtra(LinkoScheduleAlarm.EXTRA_UID)
        val ctx = context.applicationContext
        val uid = uidExtra?.takeIf { it.isNotBlank() }
            ?: Firebase.auth.currentUser?.uid
            ?: LinkoScheduleStore.getActiveUid(ctx)
            ?: return

        when (action) {
            LinkoScheduleAlarm.ACTION_EVENT_REMINDER -> {
                val ev = LinkoScheduleStore.loadEvents(ctx, uid).firstOrNull { it.id == itemId } ?: return
                if (ev.reminderSent) return
                LinkoScheduleStore.upsertEvent(ctx, uid, ev.copy(reminderSent = true))
                LinkoNotificationHelper.showEventReminderNotification(
                    context = ctx,
                    eventId = ev.id,
                    title = ev.title,
                    whenLabel = ScheduleTimeUtils.formatDateTime(ev.dateTimeMs),
                    location = ev.location
                )
            }

            LinkoScheduleAlarm.ACTION_SEND_SCHEDULED_MESSAGE -> {
                val pendingResult = goAsync()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        val msg = LinkoScheduleStore.loadScheduledMessages(ctx, uid)
                            .firstOrNull { it.id == itemId } ?: return@launch
                        if (msg.status != ScheduledMessage.STATUS_PENDING) return@launch

                        val authUid = Firebase.auth.currentUser?.uid
                        if (authUid.isNullOrBlank() || authUid != uid) {
                            return@launch
                        }

                        if (!LinkoScheduleStore.tryClaimMessage(msg.id)) return@launch
                        try {
                            val db = FirebaseFirestore.getInstance(ctx.getString(R.string.firestore_database_id))
                            val coreRepo = LinkoRepository(ctx)
                            val chatRepo = LinkoChatRepository(coreRepo)

                            val me = db.collection("users").document(uid).get().await()
                                .toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                                ?: return@launch
                            val conv = db.collection("conversations").document(msg.conversationId).get().await()
                                .toObject(Conversation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                                ?: run {
                                    LinkoScheduleStore.upsertScheduledMessage(
                                        ctx,
                                        uid,
                                        msg.copy(
                                            status = ScheduledMessage.STATUS_FAILED,
                                            errorMessage = "Conversation no longer exists"
                                        )
                                    )
                                    return@launch
                                }

                            val res = chatRepo.sendMessage(conv, me, "text", msg.text)
                            if (res.isSuccess) {
                                LinkoScheduleStore.upsertScheduledMessage(
                                    ctx,
                                    uid,
                                    msg.copy(
                                        status = ScheduledMessage.STATUS_SENT,
                                        sentAtMs = System.currentTimeMillis(),
                                        errorMessage = null
                                    )
                                )
                                LinkoNotificationHelper.showScheduledSentNotification(
                                    context = ctx,
                                    conversationId = conv.id,
                                    conversationTitle = msg.conversationTitle,
                                    preview = msg.text
                                )
                            } else {
                                LinkoScheduleStore.upsertScheduledMessage(
                                    ctx,
                                    uid,
                                    msg.copy(
                                        status = ScheduledMessage.STATUS_FAILED,
                                        errorMessage = res.exceptionOrNull()?.localizedMessage ?: "Send failed"
                                    )
                                )
                            }
                        } finally {
                            LinkoScheduleStore.releaseMessageClaim(msg.id)
                        }
                    } catch (_: Exception) {
                        // Will be retried automatically by the in-app scheduler on next launch
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }
}
