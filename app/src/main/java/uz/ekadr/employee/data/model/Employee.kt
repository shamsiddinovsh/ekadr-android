package uz.ekadr.employee.data.model

import kotlinx.serialization.Serializable
import uz.ekadr.employee.core.l10n.L
import uz.ekadr.employee.core.util.EKDate
import java.time.Instant
import java.time.Period

@Serializable
enum class Gender {
    male, female;
    val title: String get() = L("gender.$name")
}

/**
 * Employee profile. Text values (job title, department…) are organisation data and come from the
 * backend in the company's working language, so they are not localized.
 *
 * Tolerant decoding (as on iOS): the API may omit fields the employee is not allowed to see or that HR
 * has not filled in yet; they become empty instead of failing the whole profile.
 */
@Serializable
data class Employee(
    val id: String,
    val firstName: String = "",
    val lastName: String = "",
    val middleName: String = "",
    val jobTitle: String = "",
    val position: String = "",
    val department: String = "",
    val branch: String = "",
    val manager: String = "",
    val employmentDate: EKDate = Instant.now(),
    val employmentType: String = "",
    val birthDate: EKDate = Instant.EPOCH,
    val gender: Gender = Gender.male,
    val maritalStatus: String = "",
    val passportNumber: String = "",
    val pinfl: String = "",
    val phone: String = "",
    val workPhone: String = "",
    val email: String = "",
    val address: String = "",
    val emergencyContactName: String = "",
    val emergencyContactRelation: String = "",
    val emergencyContactPhone: String = "",
    val profileCompleted: Boolean = true,
) {
    val fullName: String get() = "$firstName $lastName"
    val fullLegalName: String get() = "$lastName $firstName $middleName"
    val initials: String get() = "${firstName.take(1)}${lastName.take(1)}".uppercase()

    /** Whole years and months since employment date. */
    val tenure: Pair<Int, Int>
        get() {
            val z = uz.ekadr.employee.core.util.EKCalendar.zone
            val p = Period.between(employmentDate.atZone(z).toLocalDate(), java.time.LocalDate.now(z))
            return p.years to p.months
        }
}
