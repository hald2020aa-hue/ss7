package com.beiti.budget
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
@RunWith(AndroidJUnit4::class)
class StorageTest {
 @Test fun encryptedRoomRoundTrip()=runBlocking{val context=InstrumentationRegistry.getInstrumentation().targetContext;val repository=Repository.get(context);val original=repository.load();try{val test=original.copy(ledger=original.ledger.copy(transactions=original.ledger.transactions+Tx(amount=12345,note="اختبار")));repository.save(test);assertEquals(test,repository.load());assertTrue(context.getDatabasePath("beiti-v2.db").exists())}finally{repository.save(original)}}
}
