package com.github.panwaramit.easy.groczy.slots

import com.github.panwaramit.easy.groczy.slots.models.GroczySlotBookingModel
import de.hybris.platform.core.model.order.AbstractOrderModel
import de.hybris.platform.servicelayer.config.ConfigurationService
import de.hybris.platform.servicelayer.exceptions.ModelSavingException
import groovy.transform.CompileStatic
import groovy.util.logging.Slf4j
import jakarta.annotation.Resource

import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeParseException

/** Offers the delivery windows, holds one for a cart, and gives it to the order. */
@CompileStatic
@Slf4j
class Slots {

    enum Answer {
        /** The delivery mode of the cart has no windows */
        NOT_NEEDED,
        HELD,
        /** The customer has not chosen yet, or for another delivery mode */
        MISSING,
        /** Others have taken the last place */
        FULL,
        /** There is no such window, or it is too late for it */
        CLOSED
    }

    @Resource(name = 'groczySlotStore')
    SlotStore store

    @Resource
    ConfigurationService configurationService

    Clock clock = Clock.systemUTC()

    /** What the customer can choose, and what is chosen already. */
    Map<String, Object> offer(AbstractOrderModel cart) {
        ZonedDateTime now = now()
        List<SlotWindow> windows = windows(cart)
        Map<String, Integer> taken = store.taken(windows*.code, cart.guid, now.toInstant().toEpochMilli())
        Map<LocalDate, List<Map<String, Object>>> days = new TreeMap<>()
        for (SlotWindow window : windows) {
            for (LocalDate day : window.openDays(now)) {
                days.computeIfAbsent(day) { [] as List<Map<String, Object>> }.add([
                        code: window.code, start: window.start.toString(), end: window.end.toString(), available: hasPlace(window, day, taken)] as Map<String, Object>)
            }
        }
        Map<String, Object> offer = [
                needed: !windows.isEmpty(),
                days: days.collect { LocalDate day, List<Map<String, Object>> list -> [day: day.toString(), windows: list] }] as Map<String, Object>
        GroczySlotBookingModel booking = chosen(cart, windows)
        if (booking != null && canKeep(booking, windows, taken, now)) {
            offer.put('selected', describe(booking))
        }
        return offer
    }

    Answer choose(AbstractOrderModel cart, String windowCode, String day) {
        LocalDate wanted
        try {
            wanted = LocalDate.parse(day ?: '')
        } catch (DateTimeParseException ignored) {
            return Answer.CLOSED
        }
        SlotWindow window = windows(cart).find { SlotWindow it -> it.code == windowCode }
        if (window == null) {
            return Answer.CLOSED
        }
        try {
            return take(cart, window, wanted)
        } catch (ModelSavingException ignored) {
            // Two clicks at the same moment: the other one has made the row for this cart
            return take(cart, window, wanted)
        }
    }

    /** Before the payment and before the order: is the window still there for this cart? If its time has run out, this takes it again. */
    Answer renew(AbstractOrderModel cart) {
        List<SlotWindow> windows = windows(cart)
        if (windows.isEmpty()) {
            return Answer.NOT_NEEDED
        }
        GroczySlotBookingModel booking = chosen(cart, windows)
        if (booking == null) {
            return Answer.MISSING
        }
        SlotWindow window = windows.find { SlotWindow it -> it.code == booking.windowCode }
        Answer answer = take(cart, window, LocalDate.parse(booking.deliveryDay))
        // It closed while the customer was paying. They chose it in time.
        return answer == Answer.CLOSED && isHeld(booking, now()) ? Answer.HELD : answer
    }

    /** From here on it is the order's place, for as long as the order is not cancelled. */
    void order(AbstractOrderModel cart, String orderCode) {
        if (windows(cart).isEmpty()) {
            return
        }
        GroczySlotBookingModel booking = store.ofCart(cart.guid)
        if (booking == null) {
            // The order exists already. Somebody has to call the customer.
            log.error("Order ${orderCode} has no delivery window")
            return
        }
        store.order(booking, orderCode)
    }

    Map<String, Object> ofOrder(String orderCode) {
        GroczySlotBookingModel booking = store.ofOrder(orderCode)
        return booking == null ? null : describe(booking)
    }

    private Answer take(AbstractOrderModel cart, SlotWindow window, LocalDate day) {
        return store.locked(window.code) {
            ZonedDateTime now = now()
            long millis = now.toInstant().toEpochMilli()
            if (!window.isOpen(day, now)) {
                return Answer.CLOSED
            }
            store.forgetAbandoned(window.code, millis)
            GroczySlotBookingModel mine = store.ofCart(cart.guid)
            boolean mineAlready = mine != null && mine.windowCode == window.code && mine.deliveryDay == day.toString() && isHeld(mine, now)
            if (!mineAlready && !hasPlace(window, day, store.taken([window.code], cart.guid, millis))) {
                return Answer.FULL
            }
            store.hold(cart.guid, window, day, millis + holdMinutes() * 60_000L)
            return Answer.HELD
        }
    }

    private List<SlotWindow> windows(AbstractOrderModel cart) {
        String mode = cart.deliveryMode?.code
        return mode == null ? [] as List<SlotWindow> : store.windows(mode)
    }

    private GroczySlotBookingModel chosen(AbstractOrderModel cart, List<SlotWindow> windows) {
        GroczySlotBookingModel booking = store.ofCart(cart.guid)
        return booking != null && windows.any { SlotWindow it -> it.code == booking.windowCode } ? booking : null
    }

    private static boolean canKeep(GroczySlotBookingModel booking, List<SlotWindow> windows, Map<String, Integer> taken, ZonedDateTime now) {
        SlotWindow window = windows.find { SlotWindow it -> it.code == booking.windowCode }
        LocalDate day = LocalDate.parse(booking.deliveryDay)
        return isHeld(booking, now) || (window.isOpen(day, now) && hasPlace(window, day, taken))
    }

    private static boolean isHeld(GroczySlotBookingModel booking, ZonedDateTime now) {
        return booking.heldUntil > now.toInstant().toEpochMilli()
    }

    private static boolean hasPlace(SlotWindow window, LocalDate day, Map<String, Integer> taken) {
        return (taken.get(SlotStore.key(window.code, day)) ?: 0) < window.capacity
    }

    private static Map<String, Object> describe(GroczySlotBookingModel booking) {
        return [code: booking.windowCode, day: booking.deliveryDay, start: booking.startTime, end: booking.endTime] as Map<String, Object>
    }

    private ZonedDateTime now() {
        return ZonedDateTime.now(clock).withZoneSameInstant(ZoneId.of(configurationService.configuration.getString('groczyslots.timeZone', 'Asia/Kolkata')))
    }

    private int holdMinutes() {
        return configurationService.configuration.getInt('groczyslots.holdMinutes', 30)
    }
}
