package com.github.panwaramit.easy.groczy.pay

import de.hybris.platform.cronjob.enums.CronJobResult
import de.hybris.platform.cronjob.enums.CronJobStatus
import de.hybris.platform.cronjob.model.CronJobModel
import de.hybris.platform.servicelayer.cronjob.AbstractJobPerformable
import de.hybris.platform.servicelayer.cronjob.PerformResult
import groovy.transform.CompileStatic
import org.slf4j.Logger
import org.slf4j.LoggerFactory

/** Finishes what no browser waits for: customers who closed the page after paying, servers that stopped, cancelled orders. */
@CompileStatic
class PayJob extends AbstractJobPerformable<CronJobModel> {

    private static final Logger LOG = LoggerFactory.getLogger(PayJob)
    private static final long MONTH = 30L * 24 * 60 * 60 * 1000

    PaymentStore store
    Payments payments
    PayBacks payBacks

    @Override
    PerformResult perform(CronJobModel job) {
        long now = System.currentTimeMillis()
        boolean all = each(store.toCheck(now)) { String it -> payments.advance(it, 0L) }
        all &= each(store.ofCancelledOrders(new Date(now - MONTH))) { String it -> payBacks.cancelled(it) }
        all &= each(store.payBacksToCheck(now)) { String it -> payBacks.advance(it) }
        return new PerformResult(all ? CronJobResult.SUCCESS : CronJobResult.ERROR, CronJobStatus.FINISHED)
    }

    /** One that fails must not stop the others. */
    private static boolean each(List<String> codes, Closure work) {
        boolean all = true
        for (String code : codes) {
            try {
                work.call(code)
            } catch (RuntimeException e) {
                all = false
                LOG.error("Could not go on with ${code}", e)
            }
        }
        return all
    }
}
