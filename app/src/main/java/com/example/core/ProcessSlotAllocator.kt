package com.example.core

import com.example.data.SandboxedAppEntity

/**
 * Pure allocator for the 10 pre-declared dedicated sandbox OS process slots (:sandbox_0 .. :sandbox_9).
 * Overflow apps return [SandboxedAppEntity.OVERFLOW_SLOT] (-1) and use isolated ProfileStore profiles
 * inside the separate :sandbox_overflow process.
 */
object ProcessSlotAllocator {
    fun allocateSlot(usedSlots: Collection<Int>): Int {
        val occupied = usedSlots.filter { it in 0 until SandboxedAppEntity.DEDICATED_SLOT_COUNT }.toSet()
        for (slot in 0 until SandboxedAppEntity.DEDICATED_SLOT_COUNT) {
            if (!occupied.contains(slot)) {
                return slot
            }
        }
        return SandboxedAppEntity.OVERFLOW_SLOT
    }

    fun slotLabel(slot: Int): String {
        return if (slot in 0 until SandboxedAppEntity.DEDICATED_SLOT_COUNT) {
            "Isolated PID #$slot"
        } else {
            "Overflow Profile"
        }
    }

    fun slotDataSuffix(slot: Int): String {
        return if (slot in 0 until SandboxedAppEntity.DEDICATED_SLOT_COUNT) {
            "sandbox_slot_$slot"
        } else {
            "sandbox_overflow"
        }
    }
}
