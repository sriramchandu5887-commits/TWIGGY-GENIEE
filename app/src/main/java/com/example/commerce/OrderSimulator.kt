package com.example.commerce

import android.util.Log
import com.example.data.remote.UserCommerceRepository
import com.example.model.OrderStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

/**
 * Simulates real-time order lifecycle transitions:
 * PLACED -> ACCEPTED -> PREPARING -> OUT_FOR_DELIVERY -> DELIVERED
 * and pushes live SSE-style status events straight into the user's Genie chat feed.
 */
class OrderSimulator(
    private val commerceRepo: UserCommerceRepository,
    private val scope: CoroutineScope,
) {
    private val activeJobs = ConcurrentHashMap<String, Job>()

    private val _speedMultiplier = MutableStateFlow(5) // Default 5x (~6s per stage for smooth demos)
    val speedMultiplier: StateFlow<Int> = _speedMultiplier.asStateFlow()

    fun setSpeed(speed: Int) {
        _speedMultiplier.value = speed.coerceIn(1, 30)
    }

    fun startSimulation(uid: String, orderId: String, restaurantName: String) {
        if (activeJobs[orderId]?.isActive == true) return
        val job = scope.launch {
            var consecutiveFailures = 0
            try {
                while (true) {
                    val baseDelayMs = 30_000L
                    val stepDelay = (baseDelayMs / _speedMultiplier.value).coerceAtLeast(1_500L)
                    delay(stepDelay)
                    val current = commerceRepo.getOrderOnce(uid, orderId) ?: break
                    val status = current.orderStatus
                    if (status.isTerminal) break
                    val next = status.next() ?: break
                    val res = commerceRepo.updateOrderStatus(uid, orderId, next)
                    if (res.isSuccess) {
                        consecutiveFailures = 0
                        val iconText = when (next) {
                            OrderStatus.ACCEPTED -> "Kitchen confirmed your order at $restaurantName."
                            OrderStatus.PREPARING -> "Chefs at $restaurantName are preparing your food now. Cancellation is now locked."
                            OrderStatus.OUT_FOR_DELIVERY -> "Your delivery partner picked up your order from $restaurantName!"
                            OrderStatus.DELIVERED -> "Delivered! Enjoy your meal from $restaurantName."
                            else -> "Status updated: ${next.label}"
                        }
                        commerceRepo.saveChatMessage(
                            uid = uid,
                            role = "system_event",
                            text = "LIVE TRACKING · ${next.label.uppercase()} — $iconText",
                            orderId = orderId,
                        )
                    } else {
                        consecutiveFailures++
                        Log.w("OrderSimulator", "Failed updating $orderId to $next (attempt $consecutiveFailures)", res.exceptionOrNull())
                        if (consecutiveFailures >= 3) break
                    }
                    if (next.isTerminal) break
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("OrderSimulator", "Simulation stopped for $orderId", e)
            } finally {
                activeJobs.remove(orderId)
            }
        }
        activeJobs[orderId] = job
    }

    fun stopAll() {
        activeJobs.values.forEach { it.cancel() }
        activeJobs.clear()
    }
}
