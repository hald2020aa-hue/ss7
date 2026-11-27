package com.beiti.budget
import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import androidx.work.*
import java.time.*
import java.util.concurrent.TimeUnit
class FinancialWorker(c:Context,p:WorkerParameters):CoroutineWorker(c,p){override suspend fun doWork():androidx.work.ListenableWorker.Result=try{
 val s=Repository.get(applicationContext).load().ledger
 if(s.settings.reminder && (Build.VERSION.SDK_INT<33||applicationContext.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED)){
 val d=dashboard(s);val soon=s.debts.count{it.due.isNotEmpty()&&it.due<=LocalDate.now().plusDays(3).toString()&&paid(s,it.id)<it.amount};val over=s.settings.budget.count{it.value>0&&(d.stats.categories[it.key]?:0)>=it.value}+s.settings.memberBudget.count{it.value>0&&(d.stats.members[it.key]?:0)>=it.value};val messages=mutableListOf("راجع صرفيات اليوم");if(soon>0)messages.add("$soon دين مستحق أو قريب");if(over>0)messages.add("$over ميزانية بلغت حدها");if(d.projected<0)messages.add("توقع عجز قبل المعاش");val nm=applicationContext.getSystemService(NotificationManager::class.java);nm.createNotificationChannel(NotificationChannel("finance_v2","التنبيهات المالية",NotificationManager.IMPORTANCE_DEFAULT));val pi=PendingIntent.getActivity(applicationContext,0,Intent(applicationContext,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT);nm.notify(220,Notification.Builder(applicationContext,"finance_v2").setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("ميزانية بيتي").setContentText(messages.joinToString(" • ")).setStyle(Notification.BigTextStyle().bigText(messages.joinToString(" • "))).setContentIntent(pi).setAutoCancel(true).setVisibility(Notification.VISIBILITY_PRIVATE).build())};androidx.work.ListenableWorker.Result.success()}catch(e:Exception){androidx.work.ListenableWorker.Result.retry()}}
fun schedule(c:Context,enabled:Boolean){val w=WorkManager.getInstance(c);if(!enabled){w.cancelUniqueWork("finance-v2");return};val now=LocalDateTime.now();var next=now.toLocalDate().atTime(20,0);if(next<=now)next=next.plusDays(1);w.enqueueUniquePeriodicWork("finance-v2",ExistingPeriodicWorkPolicy.KEEP,PeriodicWorkRequestBuilder<FinancialWorker>(24,TimeUnit.HOURS).setInitialDelay(Duration.between(now,next).toMillis(),TimeUnit.MILLISECONDS).build())}
