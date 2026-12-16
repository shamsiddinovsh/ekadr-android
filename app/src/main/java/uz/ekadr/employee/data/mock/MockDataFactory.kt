package uz.ekadr.employee.data.mock

import uz.ekadr.employee.core.util.EKFormat
import uz.ekadr.employee.core.util.SeededRandom
import uz.ekadr.employee.core.util.WorkCalendar
import uz.ekadr.employee.core.util.addingDays
import uz.ekadr.employee.core.util.addingMonths
import uz.ekadr.employee.core.util.at
import uz.ekadr.employee.core.util.dateOf
import uz.ekadr.employee.core.util.month
import uz.ekadr.employee.core.util.startOfDay
import uz.ekadr.employee.core.util.startOfMonth
import uz.ekadr.employee.core.util.year
import uz.ekadr.employee.data.model.*
import java.time.Instant
import java.util.Locale
import kotlin.math.roundToLong

/**
 * Builds the demo database. All dates are relative to `now`, so the demo always looks current.
 * Organisation content (names, titles, document names) is Uzbek, as it would come from the backend.
 * Same content as the iOS `MockDataFactory`.
 */
object MockDataFactory {
    const val employeeName = "Azizbek Rahimov"
    const val hrActor = "HR bo‘limi — Nilufar Saidova"
    const val managerActor = "Dilshod Karimov (bo‘lim rahbari)"

    fun makeDatabase(now: Instant): DemoDatabase {
        val today = now.startOfDay
        val shift = ShiftTemplate(
            name = "Kunduzgi smena",
            startMinute = 9 * 60, endMinute = 18 * 60,
            breakStartMinute = 13 * 60, breakEndMinute = 14 * 60,
            location = "Toshkent filiali, Amir Temur ko‘chasi 108",
            workWeekdays = WorkCalendar.defaultWorkWeekdays,
        )
        val requests = makeRequests(today)
        val payslips = makePayslips(today)
        val attendance = makeAttendance(today, shift, requests)
        return DemoDatabase(
            schemaVersion = DemoDatabase.currentSchema,
            seededAt = now,
            employee = makeEmployee(),
            passwordHash = MockDataSource.hash(MockDataSource.demoPassword),
            avatarJPEG = null,
            shift = shift,
            attendance = attendance,
            requests = requests,
            leaveEntitlement = 28,
            salary = SalaryInfo(
                baseSalary = 12_000_000.0, grade = "IT-3 (yetakchi mutaxassis)",
                paymentDay = 5, advanceDay = 20,
                bankName = "Demo Bank", cardMasked = "8600 •••• •••• 4512",
            ),
            payslips = payslips,
            documents = makeDocuments(today),
            tasks = makeTasks(today),
            announcements = makeAnnouncements(today),
            notifications = makeNotifications(today, requests, payslips, attendance),
            requestSequence = 150,
        )
    }

    // MARK: Employee

    fun makeEmployee() = Employee(
        id = "EK-001245",
        firstName = "Azizbek", lastName = "Rahimov", middleName = "Akmal o‘g‘li",
        jobTitle = "Frontend Developer",
        position = "Dasturchi",
        department = "Raqamli texnologiyalar departamenti",
        branch = "Toshkent filiali",
        manager = "Dilshod Karimov",
        employmentDate = dateOf(2022, 3, 15),
        employmentType = "To‘liq stavka, muddatsiz shartnoma",
        birthDate = dateOf(1996, 7, 12),
        gender = Gender.male,
        maritalStatus = "Uylangan",
        passportNumber = "AD 4512378",
        pinfl = "31207961234567",
        phone = "+998 90 123 45 67",
        workPhone = "+998 71 200 00 00, ichki 245",
        email = "a.rahimov@ekadr.uz",
        address = "Toshkent sh., Yunusobod tumani, 14-mavze, 22-uy",
        emergencyContactName = "Malika Rahimova",
        emergencyContactRelation = "Turmush o‘rtog‘i",
        emergencyContactPhone = "+998 93 765 43 21",
        profileCompleted = false,
    )

    // MARK: Attendance

    fun makeAttendance(today: Instant, shift: ShiftTemplate, requests: List<EmployeeRequest>): List<AttendanceRecord> {
        val records = mutableListOf<AttendanceRecord>()
        var day = today.addingDays(-95)
        while (day < today) {
            record(day, shift, requests)?.let { records.add(it) }
            day = day.addingDays(1)
        }
        return records
    }

    /** Deterministic plausible record for a past day (null for weekends / holidays). */
    fun record(day: Instant, shift: ShiftTemplate, requests: List<EmployeeRequest>): AttendanceRecord? {
        if (!WorkCalendar.isWorkday(day, shift.workWeekdays)) return null
        val base = AttendanceRecord(
            date = day, shiftStartMinute = shift.startMinute, shiftEndMinute = shift.endMinute,
            expectedMinutes = shift.expectedMinutes, status = AttendanceStatus.present, location = shift.location,
        )
        requests.firstOrNull {
            it.status == RequestStatus.approved && it.covers(day) && (it.type == RequestType.leave || it.type == RequestType.sickLeave)
        }?.let { r ->
            return base.copy(status = if (r.type == RequestType.leave) AttendanceStatus.onLeave else AttendanceStatus.sick, note = r.id)
        }
        val rng = SeededRandom((day.epochSecond / 86_400.0).toLong())
        if (rng.chance(0.03)) return base.copy(status = AttendanceStatus.absent)
        val late = rng.chance(0.14)
        val arrival = if (late) shift.startMinute + rng.int(8..35) else shift.startMinute - rng.int(0..22)
        val breakStart = shift.breakStartMinute + rng.int(-5..10)
        val breakLen = rng.int(35..60)
        val overtime = if (rng.chance(0.25)) rng.int(20..110) else 0
        val departure = shift.endMinute + overtime + (if (late) rng.int(0..20) else rng.int(-3..8))
        val rec = base.copy(
            checkIn = day.at(arrival),
            breakStart = day.at(breakStart),
            breakEnd = day.at(breakStart + breakLen),
            checkOut = day.at(departure),
        )
        return rec.copy(status = if (rec.lateMinutes > 0) AttendanceStatus.late else AttendanceStatus.present)
    }

    // MARK: Requests

    fun makeRequests(today: Instant): List<EmployeeRequest> {
        val year = today.year
        fun rid(n: Int) = String.format(Locale.US, "SR-%d-%04d", year, n)
        fun ev(s: RequestStatus, d: Instant, actor: String, c: String? = null) = RequestEvent(status = s, date = d, actor = actor, comment = c)
        val list = mutableListOf<EmployeeRequest>()

        // Past approved annual leave (4 working days).
        val pastLeaveStart = WorkCalendar.nextWorkday(today.addingDays(-130))
        val pastLeaveEnd = WorkCalendar.addWorkdays(4, pastLeaveStart)
        val pl = pastLeaveStart.addingDays(-21)
        list.add(EmployeeRequest(
            id = rid(102), type = RequestType.leave, createdAt = pl.at(10 * 60 + 12), status = RequestStatus.approved,
            history = listOf(ev(RequestStatus.submitted, pl.at(612), employeeName),
                ev(RequestStatus.inReview, pl.addingDays(1).at(570), hrActor),
                ev(RequestStatus.approved, pl.addingDays(2).at(905), managerActor, "Tasdiqlandi. Yaxshi dam oling!")),
            startDate = pastLeaveStart, endDate = pastLeaveEnd, leaveType = LeaveType.annual,
            reason = "Oilaviy sayohat", workDays = 4))

        // Upcoming annual leave — in review.
        val upStart = WorkCalendar.nextWorkday(today.addingDays(9))
        val upEnd = WorkCalendar.addWorkdays(3, upStart)
        list.add(EmployeeRequest(
            id = rid(148), type = RequestType.leave, createdAt = today.addingDays(-1).at(14 * 60), status = RequestStatus.inReview,
            history = listOf(ev(RequestStatus.submitted, today.addingDays(-1).at(14 * 60), employeeName),
                ev(RequestStatus.inReview, today.at(9 * 60 + 40), hrActor, "Bo‘lim rahbari tasdig‘i kutilmoqda.")),
            startDate = upStart, endDate = upEnd, leaveType = LeaveType.annual,
            reason = "Yil yakunida dam olish", workDays = 3))

        // Sick leave — approved.
        val sickStart = WorkCalendar.nextWorkday(today.addingDays(-48))
        val sickEnd = WorkCalendar.addWorkdays(3, sickStart)
        list.add(EmployeeRequest(
            id = rid(131), type = RequestType.sickLeave, createdAt = sickStart.at(8 * 60 + 15), status = RequestStatus.approved,
            history = listOf(ev(RequestStatus.submitted, sickStart.at(495), employeeName),
                ev(RequestStatus.approved, sickStart.addingDays(1).at(600), hrActor, "Kasallik varaqasi qabul qilindi.")),
            startDate = sickStart, endDate = sickEnd,
            reason = "Shamollash, shifokor ko‘rsatmasi bilan uyda davolanish",
            attachments = listOf(Attachment(fileName = "kasallik_varaqasi_0412.pdf", sizeBytes = 482_113)), workDays = 3))

        // Employment certificate — approved.
        val certDay = today.addingDays(-20)
        list.add(EmployeeRequest(
            id = rid(139), type = RequestType.certificate, createdAt = certDay.at(11 * 60), status = RequestStatus.approved,
            history = listOf(ev(RequestStatus.submitted, certDay.at(660), employeeName),
                ev(RequestStatus.inReview, certDay.at(760), hrActor),
                ev(RequestStatus.approved, certDay.addingDays(1).at(610), hrActor, "Ma’lumotnoma tayyor. Hujjatlar bo‘limida mavjud.")),
            certificateKind = CertificateKind.employment, copies = 1,
            reason = "Bankka kredit uchun taqdim etish"))

        // Time off — just submitted.
        val toDay = WorkCalendar.nextWorkday(today)
        list.add(EmployeeRequest(
            id = rid(149), type = RequestType.timeOff, createdAt = today.at(8 * 60 + 50), status = RequestStatus.submitted,
            history = listOf(ev(RequestStatus.submitted, today.at(530), employeeName)),
            startDate = toDay, endDate = toDay, startMinute = 15 * 60, endMinute = 17 * 60,
            reason = "Farzandimning maktabidagi ota-onalar yig‘ilishi"))

        // Business trip — rejected.
        val btStart = WorkCalendar.nextWorkday(today.addingDays(-62))
        val btEnd = WorkCalendar.addWorkdays(2, btStart)
        list.add(EmployeeRequest(
            id = rid(124), type = RequestType.businessTrip, createdAt = btStart.addingDays(-9).at(600), status = RequestStatus.rejected,
            history = listOf(ev(RequestStatus.submitted, btStart.addingDays(-9).at(600), employeeName),
                ev(RequestStatus.inReview, btStart.addingDays(-8).at(620), hrActor),
                ev(RequestStatus.rejected, btStart.addingDays(-6).at(980), managerActor, "Loyiha muddati o‘zgargani sababli safar keyinga qoldirildi.")),
            startDate = btStart, endDate = btEnd, destination = "Samarqand filiali", transport = TransportKind.train,
            reason = "Filial xodimlari uchun yangi HR tizimi bo‘yicha o‘quv mashg‘uloti", workDays = 2))

        // Shift change — cancelled.
        val scDay = WorkCalendar.nextWorkday(today.addingDays(-30))
        list.add(EmployeeRequest(
            id = rid(135), type = RequestType.shiftChange, createdAt = scDay.addingDays(-3).at(700), status = RequestStatus.cancelled,
            history = listOf(ev(RequestStatus.submitted, scDay.addingDays(-3).at(700), employeeName),
                ev(RequestStatus.cancelled, scDay.addingDays(-2).at(540), employeeName, "Xodim tomonidan bekor qilindi.")),
            startDate = scDay, endDate = scDay, shiftOption = ShiftOption.morning, colleague = "Jasur Toshmatov",
            reason = "Shaxsiy ishlar sababli"))

        // Personal data — approved.
        val pdDay = today.addingDays(-75)
        list.add(EmployeeRequest(
            id = rid(118), type = RequestType.personalData, createdAt = pdDay.at(900), status = RequestStatus.approved,
            history = listOf(ev(RequestStatus.submitted, pdDay.at(900), employeeName),
                ev(RequestStatus.approved, pdDay.addingDays(2).at(640), hrActor, "Manzil yangilandi.")),
            dataField = PersonalDataField.address, newValue = "Toshkent sh., Yunusobod tumani, 14-mavze, 22-uy",
            reason = "Yashash manzili o‘zgardi", attachments = listOf(Attachment(fileName = "propiska.jpg", sizeBytes = 1_204_331))))

        return list.sortedByDescending { it.createdAt }
    }

    // MARK: Payroll

    fun makePayslips(today: Instant): List<Payslip> {
        val list = mutableListOf<Payslip>()
        val currentMonth = today.startOfMonth
        for (offset in 0..12) {
            val period = currentMonth.addingMonths(-offset)
            val month = period.month
            val rng = SeededRandom(period.epochSecond)
            val workingDays = WorkCalendar.workdays(period, period.addingMonths(1).addingDays(-1))
            val processing = offset == 0
            val items = mutableListOf(
                PayItem(category = PayItemCategory.base, amount = 12_000_000.0),
                PayItem(category = PayItemCategory.allowance, amount = 1_200_000.0, note = "Malaka uchun ustama (10%)"),
            )
            val overtimeHours = rng.int(0..12)
            if (overtimeHours > 0) {
                items.add(PayItem(category = PayItemCategory.overtime, amount = (overtimeHours * 140_000).toDouble(), note = "$overtimeHours soat × 140 000"))
            }
            if (month in listOf(3, 6, 9, 12)) {
                items.add(PayItem(category = PayItemCategory.bonus, amount = 3_000_000.0, note = "Choraklik mukofot"))
            }
            val gross = items.sumOf { it.amount }
            items.add(PayItem(category = PayItemCategory.tax, amount = (gross * 0.12).roundToLong().toDouble(), note = "JShDS 12%"))
            items.add(PayItem(category = PayItemCategory.pension, amount = (gross * 0.001).roundToLong().toDouble(), note = "INPS 0,1%"))
            items.add(PayItem(category = PayItemCategory.union, amount = 120_000.0, note = "Kasaba uyushmasi 1%"))
            val paidAt = period.addingMonths(1).addingDays(4).at(10 * 60)
            list.add(Payslip(
                id = "PS-${period.year}-${String.format(Locale.US, "%02d", month)}",
                period = period, items = items,
                status = if (processing) PayslipStatus.processing else PayslipStatus.paid,
                paidAt = if (processing) null else paidAt,
                workedDays = if (processing) WorkCalendar.workdays(period, today) else maxOf(0, workingDays - rng.int(0..1)),
                workingDays = workingDays, overtimeHours = overtimeHours))
        }
        return list
    }

    // MARK: Documents

    fun makeDocuments(today: Instant): List<EmployeeDocument> = listOf(
        EmployeeDocument("DOC-001", "Mehnat shartnomasi", "№ 145/2022", DocumentCategory.contract, DocumentStatus.signed,
            dateOf(2022, 3, 15), null, "eKadr MChJ, HR bo‘limi", 6, 612_400,
            "Muddatsiz mehnat shartnomasi: lavozim, ish vaqti, mehnatga haq to‘lash shartlari va tomonlarning majburiyatlari.", false, dateOf(2022, 3, 15)),
        EmployeeDocument("DOC-002", "Mehnat shartnomasiga qo‘shimcha kelishuv", "№ 3", DocumentCategory.contract, DocumentStatus.pendingSignature,
            today.addingDays(-3), null, "eKadr MChJ, HR bo‘limi", 2, 184_200,
            "Yangi ish jadvali va masofaviy ishlash tartibi bo‘yicha o‘zgartirishlar. Tanishib chiqib, tasdiqlashingiz kerak.", true, null),
        EmployeeDocument("DOC-003", "Ishga qabul qilish to‘g‘risida buyruq", "№ 87-K", DocumentCategory.orders, DocumentStatus.active,
            dateOf(2022, 3, 15), null, "Bosh direktor", 1, 98_000,
            "A. Rahimovni Raqamli texnologiyalar departamentiga dasturchi lavozimiga qabul qilish haqida.", false, dateOf(2022, 3, 16)),
        EmployeeDocument("DOC-004", "Mukofotlash to‘g‘risida buyruq", "№ 501-K", DocumentCategory.orders, DocumentStatus.active,
            today.addingDays(-10), null, "Bosh direktor", 1, 102_300,
            "Choraklik natijalar bo‘yicha xodimlarni mukofotlash haqida.", true, null),
        EmployeeDocument("DOC-005", "Yillik mehnat ta’tili berish to‘g‘risida buyruq", "№ 412-K", DocumentCategory.orders, DocumentStatus.active,
            today.addingDays(-150), null, "Bosh direktor", 1, 87_500,
            "Yillik asosiy mehnat ta’tili berish haqida.", false, today.addingDays(-149)),
        EmployeeDocument("DOC-006", "Ish joyidan ma’lumotnoma", "№ 2291", DocumentCategory.certificates, DocumentStatus.active,
            today.addingDays(-19), today.addingDays(11), "HR bo‘limi", 1, 76_800,
            "Xodimning lavozimi va ish staji haqida ma’lumotnoma. Bankka taqdim etish uchun.", false, null),
        EmployeeDocument("DOC-007", "Ish haqi to‘g‘risida ma’lumotnoma", "№ 1874", DocumentCategory.certificates, DocumentStatus.expired,
            today.addingDays(-210), today.addingDays(-180), "Buxgalteriya", 1, 81_200,
            "Oxirgi 6 oylik o‘rtacha ish haqi haqida ma’lumotnoma.", false, null),
        EmployeeDocument("DOC-008", "Ichki mehnat tartib qoidalari", "2026-yil tahriri", DocumentCategory.internal, DocumentStatus.pendingSignature,
            today.addingDays(-5), null, "HR bo‘limi", 14, 1_402_000,
            "Ish vaqti, tanaffuslar, kiyinish qoidalari va intizom talablari. Barcha xodimlar tanishib chiqishi shart.", true, null),
        EmployeeDocument("DOC-009", "Axborot xavfsizligi siyosati", "v3.2", DocumentCategory.internal, DocumentStatus.signed,
            today.addingDays(-240), null, "Axborot xavfsizligi xizmati", 9, 905_100,
            "Parollar, qurilmalar va maxfiy ma’lumotlar bilan ishlash qoidalari.", false, today.addingDays(-238)),
        EmployeeDocument("DOC-010", "Korporativ etika kodeksi", "v2.0", DocumentCategory.internal, DocumentStatus.active,
            today.addingDays(-400), null, "Boshqaruv", 7, 640_000,
            "Xodimlarning kasbiy xulq-atvori va manfaatlar to‘qnashuvi bo‘yicha qoidalar.", false, today.addingDays(-399)),
        EmployeeDocument("DOC-011", "Pasport nusxasi", "AD •••• 378", DocumentCategory.personal, DocumentStatus.active,
            dateOf(2021, 8, 2), dateOf(2031, 8, 1), "Xodim tomonidan taqdim etilgan", 2, 1_830_000,
            "Shaxsni tasdiqlovchi hujjat nusxasi (shaxsiy ma’lumot).", false, null),
        EmployeeDocument("DOC-012", "Oliy ma’lumot diplomi nusxasi", "B № 0412377", DocumentCategory.personal, DocumentStatus.active,
            dateOf(2018, 6, 30), null, "Xodim tomonidan taqdim etilgan", 2, 2_105_000,
            "Bakalavr diplomi va ilovasi nusxasi.", false, null),
    )

    // MARK: Tasks

    fun makeTasks(today: Instant): List<EmployeeTask> = listOf(
        EmployeeTask("T-301", "Choraklik o‘z-o‘zini baholash anketasi", "IV chorak natijalari bo‘yicha o‘z-o‘zini baholash anketasini to‘ldiring va rahbaringizga yuboring.",
            today.addingDays(3).at(18 * 60), TaskPriority.high, TaskStatus.inProgress, "Dilshod Karimov",
            today.addingDays(-4), listOf(
                ChecklistItem(title = "Maqsadlar bajarilishini baholash", isDone = true),
                ChecklistItem(title = "Yutuqlar va qiyinchiliklarni yozish", isDone = false),
                ChecklistItem(title = "Keyingi chorak uchun 3 ta maqsad", isDone = false),
            ), null),
        EmployeeTask("T-302", "Ichki mehnat tartib qoidalari bilan tanishish", "Yangilangan ichki mehnat tartib qoidalarini o‘qib chiqing va Hujjatlar bo‘limida tasdiqlang.",
            today.addingDays(2).at(18 * 60), TaskPriority.high, TaskStatus.todo, "HR bo‘limi",
            today.addingDays(-5), emptyList(), null, relatedDocumentId = "DOC-008"),
        EmployeeTask("T-303", "Jamoa yig‘ilishi uchun hisobot", "Haftalik jamoa yig‘ilishi uchun bajarilgan ishlar bo‘yicha qisqa hisobot tayyorlang.",
            today.at(17 * 60), TaskPriority.medium, TaskStatus.inProgress, "Dilshod Karimov",
            today.addingDays(-2), listOf(
                ChecklistItem(title = "Sprint natijalari", isDone = true),
                ChecklistItem(title = "Ochiq masalalar ro‘yxati", isDone = true),
            ), null),
        EmployeeTask("T-304", "Axborot xavfsizligi bo‘yicha onlayn kurs", "Majburiy yillik onlayn kursni tugating (taxminan 40 daqiqa).",
            today.addingDays(7).at(18 * 60), TaskPriority.medium, TaskStatus.todo, "Axborot xavfsizligi xizmati",
            today.addingDays(-1), emptyList(), null),
        EmployeeTask("T-305", "Yillik tibbiy ko‘rikdan o‘tish", "Kompaniya bilan shartnoma tuzilgan klinikada yillik tibbiy ko‘rikdan o‘ting va natijani HR bo‘limiga topshiring.",
            today.addingDays(-1).at(18 * 60), TaskPriority.medium, TaskStatus.todo, "HR bo‘limi",
            today.addingDays(-20), emptyList(), null),
        EmployeeTask("T-306", "Yangi xodim bilan tanishuv suhbati", "Jamoaga qo‘shilgan yangi xodimga mentor sifatida kirish suhbatini o‘tkazing.",
            today.addingDays(-6).at(12 * 60), TaskPriority.low, TaskStatus.done, "Dilshod Karimov",
            today.addingDays(-12), emptyList(), today.addingDays(-7)),
    )

    // MARK: Announcements

    fun makeAnnouncements(today: Instant): List<Announcement> = listOf(
        Announcement("A-501", "Yangi ish jadvali joriy etildi", "1-yanvardan boshlab moslashuvchan ish boshlanish vaqti amal qiladi.",
            "Hurmatli hamkasblar!\n\nKelgusi oyning 1-sanasidan boshlab kompaniyada moslashuvchan ish boshlanish vaqti joriy etiladi: ishni 08:30 dan 09:30 gacha boshlash mumkin, kunlik ish vaqti 8 soat bo‘lib qoladi.\n\nTafsilotlar mehnat shartnomasiga qo‘shimcha kelishuvda keltirilgan. Iltimos, Hujjatlar bo‘limida kelishuv bilan tanishib chiqing.",
            today.addingDays(-1).at(16 * 60), AnnouncementCategory.news, "HR bo‘limi", false, null, null, true),
        Announcement("A-502", "Yangi yil korporativ kechasi", "Barcha xodimlarni yil yakuni tadbiriga taklif qilamiz.",
            "Yil yakunlari, mukofotlash marosimi va bayram dasturi. Ishtirokingizni oldindan tasdiqlashingizni so‘raymiz.",
            today.addingDays(-3).at(11 * 60), AnnouncementCategory.event, "Korporativ madaniyat jamoasi", false,
            today.addingDays(13).at(18 * 60 + 30), "Bosh ofis, 5-qavat, konferens-zal", false),
        Announcement("A-503", "Bepul tibbiy ko‘rik kunlari", "Hamkor klinika mutaxassislari ofisga tashrif buyuradi.",
            "Yillik tibbiy ko‘rikdan hali o‘tmagan xodimlar ofisning o‘zida ko‘rikdan o‘tishlari mumkin. Navbat HR bo‘limi orqali olinadi.",
            today.addingDays(-6).at(10 * 60), AnnouncementCategory.event, "HR bo‘limi", true,
            today.addingDays(5).at(10 * 60), "Bosh ofis, 2-qavat, 204-xona", false),
        Announcement("A-504", "2027-yil ta’til rejasi", "Yillik ta’til rejalaringizni oy oxirigacha kiriting.",
            "Keyingi yil uchun ta’til jadvalini shakllantirish maqsadida, iltimos, rejalashtirilgan ta’til sanalarini ilova orqali so‘rov sifatida yuboring yoki rahbaringiz bilan kelishing.",
            today.addingDays(-8).at(9 * 60 + 30), AnnouncementCategory.policy, "HR bo‘limi", true, null, null, false),
        Announcement("A-505", "Dekabr oyida tug‘ilganlarni tabriklaymiz!", "Shu oyda tavallud topgan 14 nafar hamkasbimizni tabriklaymiz.",
            "Sizlarga mustahkam sog‘liq, oilaviy baxt va ishlaringizda muvaffaqiyatlar tilaymiz!",
            today.addingDays(-12).at(9 * 60), AnnouncementCategory.celebration, "Korporativ madaniyat jamoasi", true, null, null, false),
        Announcement("A-506", "eKadr mobil ilovasi ishga tushdi", "Endi davomat, so‘rovlar va hujjatlar telefoningizda.",
            "Xodimlar uchun eKadr mobil ilovasi orqali ishga kelish-ketishni qayd etish, ta’til so‘rash, hisob varaqalarini ko‘rish va hujjatlar bilan tanishish mumkin.",
            today.addingDays(-15).at(12 * 60), AnnouncementCategory.news, "IT departamenti", true, null, null, false),
    )

    // MARK: Notifications

    fun makeNotifications(today: Instant, requests: List<EmployeeRequest>, payslips: List<Payslip>, attendance: List<AttendanceRecord>): List<AppNotification> {
        val list = mutableListOf<AppNotification>()
        requests.firstOrNull { it.status == RequestStatus.inReview }?.let { r ->
            list.add(AppNotification(title = "Ta’til so‘rovingiz ko‘rib chiqilmoqda", message = "${r.id} raqamli so‘rov HR bo‘limi tomonidan qabul qilindi va rahbar tasdig‘iga yuborildi.",
                date = today.at(9 * 60 + 40), category = NotificationCategory.requests, isRead = false, link = DeepLink.Request(r.id)))
        }
        list.add(AppNotification(title = "Yangi hujjat: imzolash kutilmoqda", message = "Mehnat shartnomasiga qo‘shimcha kelishuv № 3 bilan tanishib chiqing.",
            date = today.addingDays(-3).at(15 * 60), category = NotificationCategory.requests, isRead = false, link = DeepLink.Document("DOC-002")))
        list.add(AppNotification(title = "Kompaniya yangiligi", message = "Yangi ish jadvali joriy etildi. Batafsil ma’lumot e’londa.",
            date = today.addingDays(-1).at(16 * 60), category = NotificationCategory.news, isRead = false, link = DeepLink.AnnouncementLink("A-501")))
        payslips.firstOrNull { it.status == PayslipStatus.paid }?.let { p ->
            list.add(AppNotification(title = "Ish haqi o‘tkazildi", message = "${p.periodTitle} uchun ish haqi kartangizga o‘tkazildi. Hisob varaqasi tayyor.",
                date = p.paidAt ?: today, category = NotificationCategory.payroll, isRead = true, link = DeepLink.PayslipLink(p.id)))
        }
        attendance.lastOrNull { it.status == AttendanceStatus.late }?.let { late ->
            list.add(AppNotification(title = "Kechikish qayd etildi", message = "${EKFormat.shortDate(late.date)} kuni ishga ${late.lateMinutes} daqiqa kechikib keldingiz.",
                date = late.checkIn ?: late.date, category = NotificationCategory.attendance, isRead = true, link = DeepLink.Attendance))
        }
        list.add(AppNotification(title = "Yangi vazifa", message = "Choraklik o‘z-o‘zini baholash anketasini to‘ldirish vazifasi biriktirildi.",
            date = today.addingDays(-4).at(10 * 60), category = NotificationCategory.tasks, isRead = true, link = DeepLink.Task("T-301")))
        list.add(AppNotification(title = "Ma’lumotnoma tayyor", message = "Ish joyidan ma’lumotnoma tayyorlandi va Hujjatlar bo‘limiga qo‘shildi.",
            date = today.addingDays(-19).at(10 * 60 + 10), category = NotificationCategory.requests, isRead = true, link = DeepLink.Document("DOC-006")))
        list.add(AppNotification(title = "Tadbir: Yangi yil korporativ kechasi", message = "Ishtirokingizni tasdiqlashni unutmang.",
            date = today.addingDays(-3).at(11 * 60), category = NotificationCategory.news, isRead = true, link = DeepLink.AnnouncementLink("A-502")))
        return list.sortedByDescending { it.date }
    }
}
