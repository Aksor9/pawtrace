package org.pawtrace.core.domain.command

import org.pawtrace.core.common.AppError
import org.pawtrace.core.common.AppResult
import org.pawtrace.core.model.PublicKey

/**
 * Who a collar obeys after this command, from who it obeys [now]. It never stays without anybody, because then
 * only a cable or Bluetooth could change it.
 *
 * @param limit how many keys fit in a collar.
 */
internal fun CommandRecord.administrators(
    now: Set<PublicKey>,
    limit: Int,
): AppResult<Set<PublicKey>> {
    val changed = key ?: return AppResult.Err(AppError.InvalidInput("key"))
    val after = if (type == CommandType.ADD_ADMINISTRATOR) now + changed else now - changed
    return when {
        after.size > maxOf(limit, now.size) -> AppResult.Err(AppError.AdministratorsFull)
        after.isEmpty() -> AppResult.Err(AppError.InvalidInput("administrators"))
        else -> AppResult.Ok(after)
    }
}
