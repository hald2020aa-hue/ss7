package com.beiti.budget

import android.Manifest
import android.app.KeyguardManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Bundle
import android.os.Build
import androidx.core.content.FileProvider
import java.io.File
import android.speech.RecognizerIntent
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.compose.runtime.*
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.time.LocalDate

class MainActivity:FragmentActivity(){
 private val prefs by lazy{getSharedPreferences("options",0)}
 private val repo by lazy{Repository.get(this)}
 private var data by mutableStateOf<Backup?>(null)
 private var error by mutableStateOf("")
 private var busy by mutableStateOf(false)
 private var unlocked by mutableStateOf(false)
 private var lockEnabled by mutableStateOf(false)
 private var message by mutableStateOf("")
 private var voice by mutableStateOf("")
 private var photo by mutableStateOf("")
 private var incoming by mutableStateOf<Backup?>(null)
 private var authPending=false;private var external=false
 private var exportPending:Pair<String,String>?=null
 private val export=registerForActivityResult(ActivityResultContracts.StartActivityForResult()){r->external=false;val p=exportPending;exportPending=null;val u=r.data?.data;if(u!=null&&p!=null)task{withContext(Dispatchers.IO){contentResolver.openOutputStream(u,"wt")!!.use{Exports.write(p.first,p.second,it)}};message="تم حفظ الملف"}}
 private val restore=registerForActivityResult(ActivityResultContracts.OpenDocument()){u->external=false;if(u!=null)task{incoming=withContext(Dispatchers.IO){contentResolver.openInputStream(u)!!.use{input->val bytes=ByteArrayOutputStream();val buf=ByteArray(8192);while(true){val n=input.read(buf);if(n<0)break;bytes.write(buf,0,n);require(bytes.size()<=32_000_000){"الملف كبير جداً"}};Codec.decode(bytes.toString("UTF-8"))}}}}
 private var pendingCamera:File?=null
 private val camera=registerForActivityResult(ActivityResultContracts.TakePicture()){ok->external=false;val file=pendingCamera;pendingCamera=null;if(file!=null){if(ok)task{try{photo=withContext(Dispatchers.IO){val opts=BitmapFactory.Options().apply{inJustDecodeBounds=true};BitmapFactory.decodeFile(file.absolutePath,opts);require(opts.outWidth>0&&opts.outHeight>0){"صورة غير صالحة"};var sample=1;while(maxOf(opts.outWidth,opts.outHeight)/sample>2200)sample*=2;val bitmap=BitmapFactory.decodeFile(file.absolutePath,BitmapFactory.Options().apply{inSampleSize=sample})?:error("تعذر قراءة الفاتورة");compress(bitmap)}}finally{file.delete()}}else file.delete()}}
 private val gallery=registerForActivityResult(ActivityResultContracts.GetContent()){u->external=false;if(u!=null)task{val result=withContext(Dispatchers.IO){val opts=BitmapFactory.Options().apply{inJustDecodeBounds=true};contentResolver.openInputStream(u)!!.use{BitmapFactory.decodeStream(it,null,opts)};require(opts.outWidth>0&&opts.outHeight>0){"صورة غير صالحة"};var sample=1;while(maxOf(opts.outWidth,opts.outHeight)/sample>2200)sample*=2;val b=contentResolver.openInputStream(u)!!.use{BitmapFactory.decodeStream(it,null,BitmapFactory.Options().apply{inSampleSize=sample})}?:error("تعذر قراءة الصورة");compress(b)};photo=result}}
 private val speech=registerForActivityResult(ActivityResultContracts.StartActivityForResult()){r->external=false;voice=r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()}
 private val permission=registerForActivityResult(ActivityResultContracts.RequestPermission()){if(!it)message="لم يتم السماح بالإشعارات"}
 private val credential=registerForActivityResult(ActivityResultContracts.StartActivityForResult()){r->authPending=false;if(r.resultCode==RESULT_OK)authenticated(enableRequest)}
 private var enableRequest=false
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);pendingCamera=savedInstanceState?.getString("cameraPath")?.let{File(it)};external=pendingCamera!=null;File(cacheDir,"receipts").listFiles()?.filter{it!=pendingCamera&&System.currentTimeMillis()-it.lastModified()>3600000}?.forEach{it.delete()};window.addFlags(WindowManager.LayoutParams.FLAG_SECURE);lockEnabled=prefs.getBoolean("lock",false);unlocked=!lockEnabled;setContent{BudgetTheme{BudgetRoot(data,error,busy,unlocked,lockEnabled,message,voice,photo,incoming,onMessageClear={message=""},onVoiceClear={voice=""},onPhotoClear={photo=""},onRetry={load()},onUnlock={authenticate(false)},onLock={if(lockEnabled){prefs.edit().putBoolean("lock",false).apply();lockEnabled=false}else authenticate(true)},onSave={next->save(next)},onPhoto={launchCamera()},onGallery={launchGallery()},onSpeech={launchSpeech()},onExport={kind,raw->launchExport(kind,raw)},onRestore={try{external=true;restore.launch(arrayOf("application/json","application/octet-stream","text/plain"))}catch(e:Exception){external=false;message="تعذر فتح الملفات"}},onConfirmRestore={yes->val b=incoming;incoming=null;if(yes&&b!=null)save(b)})}};if(unlocked)load()}
 override fun onSaveInstanceState(outState:Bundle){pendingCamera?.let{outState.putString("cameraPath",it.absolutePath)};super.onSaveInstanceState(outState)}
 override fun onStop(){super.onStop();if(lockEnabled&&!external&&!authPending){unlocked=false;data=null;photo="";voice="";incoming=null}}
 private fun task(block:suspend ()->Unit){if(busy)return;busy=true;lifecycleScope.launch{try{block()}catch(e:Exception){message=e.message?.take(160)?:"تعذر إتمام العملية"}finally{busy=false;if(reloadAfterTask){reloadAfterTask=false;if(unlocked&&data==null)load()}}}}
 private fun load(){task{error="";try{val b=withContext(Dispatchers.IO){repo.load()};if(unlocked)data=b;schedule(this@MainActivity,b.ledger.settings.reminder)}catch(e:Exception){error="تعذر قراءة البيانات المحفوظة. لم يتم استبدالها. يمكنك استعادة نسخة احتياطية موثوقة."}}}
 private fun save(b:Backup){if(!unlocked)return;task{withContext(Dispatchers.IO){repo.save(b)};if(unlocked)data=b;error="";schedule(this@MainActivity,b.ledger.settings.reminder);if(b.ledger.settings.reminder&&Build.VERSION.SDK_INT>=33&&checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)permission.launch(Manifest.permission.POST_NOTIFICATIONS);message="تم الحفظ"}}
 private var reloadAfterTask=false
 private fun authenticated(enable:Boolean){authPending=false;if(enable){prefs.edit().putBoolean("lock",true).apply();lockEnabled=true};unlocked=true;if(data==null){if(busy)reloadAfterTask=true else load()}}
 private fun authenticate(enable:Boolean){if(authPending)return;val km=getSystemService(KeyguardManager::class.java);if(!km.isDeviceSecure){message="اضبط قفل الشاشة أولاً";return};enableRequest=enable;authPending=true;val auth=BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL;if(Build.VERSION.SDK_INT>=30&&BiometricManager.from(this).canAuthenticate(auth)==BiometricManager.BIOMETRIC_SUCCESS){try{BiometricPrompt(this,ContextCompat.getMainExecutor(this),object:BiometricPrompt.AuthenticationCallback(){override fun onAuthenticationSucceeded(r:BiometricPrompt.AuthenticationResult){authenticated(enable)};override fun onAuthenticationError(code:Int,msg:CharSequence){authPending=false;message=msg.toString()}}).authenticate(BiometricPrompt.PromptInfo.Builder().setTitle("ميزانية بيتي").setSubtitle("تحقق من هويتك").setAllowedAuthenticators(auth).build());return}catch(_:Exception){}};try{val i=km.createConfirmDeviceCredentialIntent("ميزانية بيتي","تحقق من هويتك");if(i==null){authPending=false;message="قفل الجهاز غير متاح"}else credential.launch(i)}catch(_:Exception){authPending=false;message="تعذر فتح قفل الجهاز"}}
 private fun compress(b:Bitmap):String {val ratio=(1600.0/maxOf(b.width,b.height)).coerceAtMost(1.0);val scaled=if(ratio<1)Bitmap.createScaledBitmap(b,(b.width*ratio).toInt().coerceAtLeast(1),(b.height*ratio).toInt().coerceAtLeast(1),true)else b;return ByteArrayOutputStream().use{var quality=85;do{it.reset();scaled.compress(Bitmap.CompressFormat.JPEG,quality,it);quality-=10}while(it.size()>700000&&quality>=35);require(it.size()<=700000){"الصورة كبيرة جداً"};Base64.encodeToString(it.toByteArray(),Base64.NO_WRAP)}}
 private fun launchCamera(){try{val folder=File(cacheDir,"receipts").apply{mkdirs()};val file=File.createTempFile("invoice-",".jpg",folder);pendingCamera=file;external=true;camera.launch(FileProvider.getUriForFile(this,"$packageName.receipts",file))}catch(_:Exception){pendingCamera?.delete();pendingCamera=null;external=false;message="الكاميرا غير متاحة"}}
 private fun launchGallery(){try{external=true;gallery.launch("image/*")}catch(_:Exception){external=false;message="تعذر فتح الصور"}}
 private fun launchSpeech(){try{external=true;speech.launch(Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,RecognizerIntent.LANGUAGE_MODEL_FREE_FORM).putExtra(RecognizerIntent.EXTRA_LANGUAGE,"ar-YE").putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE,true))}catch(_:Exception){external=false;message="خدمة التعرف على الكلام غير متاحة"}}
 private fun launchExport(kind:String,raw:String){try{exportPending=kind to raw;external=true;val mime=when(kind){"xlsx"->"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";"pdf"->"application/pdf";"csv"->"text/csv";else->"application/json"};export.launch(Intent(Intent.ACTION_CREATE_DOCUMENT).setType(mime).addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_TITLE,"BeitiBudget-${LocalDate.now()}.$kind"))}catch(_:Exception){external=false;exportPending=null;message="تعذر فتح الملفات"}}
}
