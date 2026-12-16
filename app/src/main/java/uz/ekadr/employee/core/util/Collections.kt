package uz.ekadr.employee.core.util

/** Copy of the list with element `index` replaced by `transform(it)`. */
fun <T> List<T>.updated(index: Int, transform: (T) -> T): List<T> =
    mapIndexed { i, v -> if (i == index) transform(v) else v }

/** Copy of the list with every element matching `predicate` transformed. */
fun <T> List<T>.updatedWhere(predicate: (T) -> Boolean, transform: (T) -> T): List<T> =
    map { if (predicate(it)) transform(it) else it }
