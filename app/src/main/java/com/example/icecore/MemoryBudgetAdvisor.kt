package com.example.icecore

/**
 * Calculates safe JVM heap bounds preserving sufficient Android OS & GPU driver headroom
 * to prevent Low Memory Killer (lmkd) SIGKILL crashes.
 */
class MemoryBudgetAdvisor {

    fun calculatePlan(
        hardware: DeviceHardwareSnapshot,
        profile: PerformanceProfile,
        requestedRamMb: Int? = null
    ): MemoryBudgetPlan {
        val totalMb = hardware.totalRamMb.toInt().coerceAtLeast(2048)
        val osHeadroomMb = when {
            totalMb <= 4096 -> 1600
            totalMb <= 6144 -> 2048
            else -> 2560
        }
        val maxSafeHeapMb = (totalMb - osHeadroomMb).coerceIn(768, 8192)
        val minHeapMb = 768

        val profileTarget = when (profile) {
            PerformanceProfile.ULTRA_LIGHTWEIGHT -> (totalMb * 0.32).toInt().coerceIn(768, 1792)
            PerformanceProfile.BALANCED -> (totalMb * 0.45).toInt().coerceIn(1024, 3072)
            PerformanceProfile.PERFORMANCE -> (totalMb * 0.52).toInt().coerceIn(1536, 4608)
            PerformanceProfile.CUSTOM -> requestedRamMb ?: (totalMb * 0.45).toInt()
        }.coerceIn(minHeapMb, maxSafeHeapMb)

        val effectiveHeap = (requestedRamMb ?: profileTarget).coerceIn(512, 16384)
        val warning = when {
            effectiveHeap > maxSafeHeapMb ->
                "Allocated ${effectiveHeap}MB exceeds safe ceiling (${maxSafeHeapMb}MB) for ${totalMb}MB device RAM. Android LMK may terminate the game."
            hardware.availableRamMb in 1..900 ->
                "Low free system RAM (${hardware.availableRamMb}MB available). Close background apps before launching."
            else -> null
        }

        val jvmArgs = when (profile) {
            PerformanceProfile.ULTRA_LIGHTWEIGHT ->
                "-XX:+UseSerialGC -XX:+UnlockExperimentalVMOptions -XX:GCTimeRatio=9"
            PerformanceProfile.BALANCED ->
                "-XX:+UseG1GC -XX:MaxGCPauseMillis=35 -XX:G1HeapRegionSize=16M -XX:+ParallelRefProcEnabled"
            PerformanceProfile.PERFORMANCE ->
                "-XX:+UseG1GC -XX:MaxGCPauseMillis=25 -XX:+UnlockExperimentalVMOptions -XX:G1NewSizePercent=20 -XX:G1ReservePercent=15 -XX:+UseStringDeduplication"
            PerformanceProfile.CUSTOM ->
                "-XX:+UseG1GC -XX:MaxGCPauseMillis=30"
        }

        return MemoryBudgetPlan(
            minHeapMb = minHeapMb,
            recommendedHeapMb = profileTarget,
            maxSafeHeapMb = maxSafeHeapMb,
            osHeadroomMb = osHeadroomMb,
            recommendedJvmArgs = jvmArgs,
            warningMessage = warning
        )
    }
}
