package com.beiti.budget
import java.time.LocalDate
fun main(){val date=LocalDate.parse("2026-11-28");var count=0;fun checkTest(name:String,fn:()->Unit){fn();println("PASS $name");count++}
 checkTest("empty"){check(dashboard(Ledger(),date).stats.forecast==0L);validate(Ledger())}
 checkTest("payday"){check(cycle(LocalDate.parse("2026-02-28"),31).next.toString()=="2026-03-31")}
 checkTest("salary"){val s=Ledger(settings=Settings(salary=50000000,allowance=1000000,fixedDeduction=200000,deduction=500000),attendance=listOf(Attendance(date=date.toString(),deduction=500000)),transactions=listOf(Tx(amount=1000000,date=date.toString())));check(dashboard(s,date).stats.forecast==49300000L);check(dashboard(s.copy(salaryReceipts=listOf(Salary(period="2026-11",date=date.toString(),amount=50300000))),date).stats.forecast==49300000L)}
 checkTest("debt"){val d=Debt(id="d",person="A",amount=50000,date="2026-11-27",due="2026-12-01",installment=15000);val s=Ledger(debts=listOf(d),payments=listOf(Payment(debtId="d",amount=5000,date=date.toString())));check(dashboard(s,date).due==15000L);check(dashboard(s,date).stats.net== -5000L);validate(s);check(runCatching{validate(s.copy(payments=listOf(Payment(debtId="d",amount=50001,date=date.toString()))))}.isFailure)}
 checkTest("saving"){val g=Goal(id="g",name="goal",target=10000);val s=Ledger(goals=listOf(g),transactions=listOf(Tx(type="saving",amount=5000,goalId="g",date=date.toString()),Tx(type="withdraw",amount=1000,goalId="g",date=date.toString())));check(saved(s,"g")==4000L);check(dashboard(s,date).stats.net== -4000L);validate(s)}
 checkTest("family"){val s=Ledger(transactions=listOf(Tx(amount=100,member="A",date=date.toString()),Tx(amount=200,member="B",date=date.toString())));check(dashboard(s,date).stats.members["A"]==100L);check(dashboard(s,date).stats.expense==300L)}
 checkTest("money"){check(moneyInput("٢٬٥٠٠٫٥٠")==250050L);check(moneyInput("0.10")==10L);check(runCatching{moneyInput("0.001")}.isFailure)}
 checkTest("date validation"){check(runCatching{validate(Ledger(transactions=listOf(Tx(amount=1,date="2026-02-30"))))}.isFailure)}
 checkTest("archive"){val s=Ledger(transactions=listOf(Tx(amount=100,date="2026-11-30"),Tx(amount=200,date="2026-12-01")));check(stats(s,LocalDate.parse("2026-11-01"),LocalDate.parse("2026-12-01")).expense==100L)}
 checkTest("duplicate salary"){val r=Salary(period="2026-11",date=date.toString(),amount=1);check(runCatching{validate(Ledger(salaryReceipts=listOf(r,r.copy(id="b"))))}.isFailure)}
 checkTest("projection"){val s=Ledger(settings=Settings(salary=100000),transactions=listOf(Tx(amount=90000,date=date.toString())));check(dashboard(s,date).projected<0)}
 checkTest("voice"){check(voiceEntry("صرفت خمسة آلاف ريال مقاضي للبيت").amount==500000L);check(voiceEntry("صرفت ٥ آلاف ريال").amount==500000L);check(voiceEntry("استلمت ألفين").amount==200000L);check(voiceEntry("صرفت ٢٥٠٠ علاج").category=="الصحة")}
 println("$count tests passed")}
