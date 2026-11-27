package com.beiti.budget

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.util.UUID
import java.math.BigDecimal
import java.math.RoundingMode
import kotlinx.serialization.Serializable

fun id()=UUID.randomUUID().toString()
fun today()=LocalDate.now().toString()
val categories=listOf("البيت","الأكل","الصحة","الشخصية","الأسرة","النقل","التعليم","أخرى")
@Serializable data class Settings(val salary:Long=0,val allowance:Long=0,val fixedDeduction:Long=0,val deduction:Long=0,val payday:Int=25,val currency:String="ر.ي",val budget:Map<String,Long> = emptyMap(),val members:List<String> = emptyList(),val memberBudget:Map<String,Long> = emptyMap(),val reminder:Boolean=false)
@Serializable data class Tx(val id:String=com.beiti.budget.id(),val type:String="expense",val amount:Long=0,val category:String="البيت",val member:String="",val note:String="",val date:String=today(),val goalId:String="",val receipt:String="")
@Serializable data class Attendance(val id:String=com.beiti.budget.id(),val date:String=today(),val status:String="absent",val deduction:Long=0,val note:String="")
@Serializable data class Debt(val id:String=com.beiti.budget.id(),val kind:String="owe",val person:String="",val amount:Long=0,val date:String=today(),val due:String="",val note:String="",val installment:Long=0)
@Serializable data class Payment(val id:String=com.beiti.budget.id(),val debtId:String="",val amount:Long=0,val date:String=today())
@Serializable data class Goal(val id:String=com.beiti.budget.id(),val name:String="",val target:Long=0)
@Serializable data class Salary(val id:String=com.beiti.budget.id(),val period:String="",val date:String=today(),val amount:Long=0,val gross:Long=0,val allowance:Long=0,val deduction:Long=0)
@Serializable data class Ledger(val version:Int=2,val settings:Settings=Settings(),val transactions:List<Tx> = emptyList(),val attendance:List<Attendance> = emptyList(),val debts:List<Debt> = emptyList(),val payments:List<Payment> = emptyList(),val goals:List<Goal> = emptyList(),val salaryReceipts:List<Salary> = emptyList())
@Serializable data class Backup(val ledger:Ledger,val receipts:Map<String,String> = emptyMap())
const val MAX_MONEY=100_000_000_000_000L
fun moneyInput(raw:String):Long { val s=raw.trim().map{ when(it){in '٠'..'٩'->('0'+(it-'٠'));in '۰'..'۹'->('0'+(it-'۰'));'٫'->'.';else->it} }.joinToString("").replace(",","").replace("٬",""); val x=BigDecimal(s).setScale(2,RoundingMode.UNNECESSARY).movePointRight(2).longValueExact(); require(x in 0..MAX_MONEY){"المبلغ خارج النطاق"};return x }
fun moneyText(v:Long)=BigDecimal.valueOf(v,2).stripTrailingZeros().toPlainString()
fun validDate(s:String)=runCatching{LocalDate.parse(s).toString()==s}.getOrDefault(false)
fun paid(s:Ledger,key:String)=s.payments.filter{it.debtId==key}.sumOf{it.amount}
fun saved(s:Ledger,key:String)=s.transactions.filter{it.goalId==key}.sumOf{if(it.type=="saving")it.amount else -it.amount}
fun validate(s:Ledger):Ledger {
 fun amt(x:Long)=x in 0..MAX_MONEY
 fun unique(ids:List<String>)=ids.all{it.isNotBlank()}&&ids.distinct().size==ids.size
 val t=s.settings
 require((s.transactions.flatMap{listOf(it.category,it.member,it.note,it.receipt)}+s.attendance.map{it.note}+s.debts.flatMap{listOf(it.person,it.note)}+s.goals.map{it.name}+t.members).all{it.length<=1000}){"النص طويل جداً"}
 val allAmounts=s.transactions.map{it.amount}+s.attendance.map{it.deduction}+s.debts.map{it.amount}+s.payments.map{it.amount}+s.goals.map{it.target}+s.salaryReceipts.map{it.amount}
 require(allAmounts.size<=100000&&allAmounts.all(::amt)&&allAmounts.fold(0L){a,v->Math.addExact(a,v)}<=100_000_000_000_000_000L){"حجم السجلات أو إجمالي المبالغ يتجاوز الحد"}
 require(s.version==2 && t.payday in 1..31 && t.currency.isNotBlank() && t.currency.length<=12 && listOf(t.salary,t.allowance,t.fixedDeduction,t.deduction).all(::amt) && t.budget.values.all(::amt)&&t.memberBudget.values.all(::amt)&&t.members.distinct().size==t.members.size&&t.members.none{it.isBlank()}){"إعدادات غير صالحة"}
 require(unique(s.transactions.map{it.id})&&s.transactions.all{it.amount>0&&amt(it.amount)&&validDate(it.date)&&it.type in listOf("expense","income","saving","withdraw")&&(if(it.type in listOf("saving","withdraw"))s.goals.any{g->g.id==it.goalId} else it.goalId.isEmpty())}){"عمليات غير صالحة"}
 require(unique(s.attendance.map{it.id})&&s.attendance.map{it.date}.distinct().size==s.attendance.size&&s.attendance.all{validDate(it.date)&&amt(it.deduction)&&it.status in listOf("absent","leave","present")&&(it.status=="absent"||it.deduction==0L)}){"سجل عمل غير صالح"}
 require(unique(s.debts.map{it.id})&&s.debts.all{it.person.isNotBlank()&&it.amount>0&&amt(it.amount)&&amt(it.installment)&&it.kind in listOf("owe","owed")&&validDate(it.date)&&(it.due.isEmpty()||validDate(it.due))&&paid(s,it.id)<=it.amount}){"دين غير صالح أو السداد يتجاوز الدين"}
 require(unique(s.payments.map{it.id})&&s.payments.all{p->p.amount>0&&amt(p.amount)&&validDate(p.date)&&s.debts.any{it.id==p.debtId&&p.date>=it.date}}){"دفعة غير صالحة"}
 require(unique(s.goals.map{it.id})&&s.goals.all{it.name.isNotBlank()&&it.target>0&&amt(it.target)&&saved(s,it.id)>=0}){"هدف ادخار غير صالح"}
 require(unique(s.salaryReceipts.map{it.id})&&s.salaryReceipts.map{it.period}.distinct().size==s.salaryReceipts.size&&s.salaryReceipts.all{validDate(it.date)&&runCatching{YearMonth.parse(it.period).toString()==it.period}.getOrDefault(false)&&listOf(it.amount,it.gross,it.allowance,it.deduction).all(::amt)}){"معاش غير صالح أو مكرر"}
 return s
}
data class Cycle(val start:LocalDate,val next:LocalDate,val period:String,val days:Long)
fun cycle(date:LocalDate,payday:Int):Cycle {fun pay(m:YearMonth)=m.atDay(payday.coerceAtMost(m.lengthOfMonth()))
 val m=YearMonth.from(date);val start=if(date>=pay(m))pay(m)else pay(m.minusMonths(1));val next=pay(YearMonth.from(start).plusMonths(1));return Cycle(start,next,YearMonth.from(start).toString(),ChronoUnit.DAYS.between(date,next).coerceAtLeast(1))}
data class Stats(val expense:Long,val income:Long,val salary:Long,val deduction:Long,val out:Long,val incoming:Long,val saving:Long,val withdraw:Long,val forecast:Long,val net:Long,val categories:Map<String,Long>,val members:Map<String,Long>)
fun stats(s:Ledger,start:LocalDate,end:LocalDate,planned:Long=0):Stats {
 fun within(d:String)=d>=start.toString()&&d<end.toString()
 val tx=s.transactions.filter{within(it.date)};fun sum(k:String)=tx.filter{it.type==k}.sumOf{it.amount}
 val e=sum("expense");val i=sum("income");val sv=sum("saving");val w=sum("withdraw");val r=s.salaryReceipts.filter{within(it.date)};val sal=r.sumOf{it.amount};val ded=s.attendance.filter{within(it.date)&&it.status=="absent"}.sumOf{it.deduction};val p=s.payments.filter{within(it.date)};val out=p.filter{p1->s.debts.any{it.id==p1.debtId&&it.kind=="owe"}}.sumOf{it.amount};val inc=p.filter{p1->s.debts.any{it.id==p1.debtId&&it.kind=="owed"}}.sumOf{it.amount};val flow=i+inc+w-e-out-sv
 return Stats(e,i,sal,ded,out,inc,sv,w,(if(r.isNotEmpty())sal else (planned-ded).coerceAtLeast(0))+flow,sal+flow,tx.filter{it.type=="expense"}.groupingBy{it.category}.fold(0L){a,x->a+x.amount},tx.filter{it.type=="expense"}.groupingBy{it.member.ifBlank{"غير محدد"}}.fold(0L){a,x->a+x.amount})
}
data class Dashboard(val cycle:Cycle,val stats:Stats,val daily:Long,val projected:Long,val due:Long)
fun dashboard(s:Ledger,date:LocalDate=LocalDate.now()):Dashboard {val c=cycle(date,s.settings.payday);val v=stats(s,c.start,c.next,s.settings.salary+s.settings.allowance-s.settings.fixedDeduction);val elapsed=(ChronoUnit.DAYS.between(c.start,date)+1).coerceAtLeast(1);val remaining=(c.days-1).coerceAtLeast(0);val upcoming=s.debts.filter{it.kind=="owe"&&it.due.isNotEmpty()&&it.due<c.next.toString()}.sumOf{(it.amount-paid(s,it.id)).coerceAtLeast(0).let{b->if(it.installment>0)minOf(b,it.installment)else b}};return Dashboard(c,v,(v.forecast-upcoming).coerceAtLeast(0)/c.days,v.forecast-(v.expense.toDouble()/elapsed*remaining).toLong()-upcoming,upcoming)}

fun voiceEntry(text:String):Tx {val normalized=text.map{when(it){in '٠'..'٩'->('0'+(it-'٠'));in '۰'..'۹'->('0'+(it-'۰'));else->it}}.joinToString("");val digit=Regex("[0-9]+(?:[.,٬٫][0-9]+)*").find(normalized)?.value;val words=linkedMapOf("ألفين" to 2000L,"الفين" to 2000L,"خمسة" to 5L,"عشرة" to 10L,"أربعة" to 4L,"ثلاثة" to 3L,"ستة" to 6L,"سبعة" to 7L,"ثمانية" to 8L,"تسعة" to 9L,"عشرين" to 20L,"ثلاثين" to 30L,"خمسين" to 50L,"ألف" to 1L,"الف" to 1L);val thousands=Regex("آلاف|الاف|ألف|الف").containsMatchIn(normalized)&&!normalized.contains("لفين");val amount=runCatching{val base=if(digit!=null)moneyInput(digit)else (words.entries.firstOrNull{normalized.contains(it.key)}?.value?:0L)*100;Math.multiplyExact(base,if(thousands)1000L else 1L).also{require(it<=MAX_MONEY)}}.getOrDefault(0L);val cat=when{Regex("دواء|علاج|مستشفى|صيدل").containsMatchIn(text)->"الصحة";Regex("مقاضي|أكل|اكل|مطعم|خبز|لحوم|خضار").containsMatchIn(text)->"الأكل";Regex("بيت|غاز|ماء|كهرباء|إيجار").containsMatchIn(text)->"البيت";Regex("بنزين|مواصلات|تاكسي").containsMatchIn(text)->"النقل";else->"أخرى"};return Tx(amount=amount,category=cat,note=text,type=if(Regex("استلمت|قبضت|دخل").containsMatchIn(text))"income" else "expense")}
