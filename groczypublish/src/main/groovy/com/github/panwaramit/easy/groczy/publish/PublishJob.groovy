package com.github.panwaramit.easy.groczy.publish

import com.sap.cx.boosters.easy.core.cronjob.EasyJobPerformable
import com.sap.cx.boosters.easy.core.model.EasyCronJobModel
import de.hybris.platform.cronjob.enums.CronJobResult
import de.hybris.platform.cronjob.enums.CronJobStatus
import de.hybris.platform.servicelayer.cronjob.PerformResult
import jakarta.annotation.Resource

/**
 * Publishes what its cron job names: <code>{"catalogs": ["groczyProductCatalog"], "index": "groczyIndex"}</code>.
 * Catalogs go online in this order, so products come before the pages that show them.
 * The index comes last and only after all catalogs, because it reads what is online.
 */
class PublishJob extends EasyJobPerformable {

    @Resource(name = 'groczyPublisher')
    Publisher publisher

    @Override
    protected PerformResult performInternal(EasyCronJobModel cronJob, Map configuration) {
        List<String> catalogs = (configuration.catalogs ?: []) as List<String>
        boolean done = true
        catalogs.eachWithIndex { String catalog, int i ->
            done &= publisher.synchronise(catalog, catalogs.take(i).toSet())
        }
        if (done && configuration.index) {
            done = publisher.index(configuration.index as String)
        }
        return new PerformResult(done ? CronJobResult.SUCCESS : CronJobResult.FAILURE, CronJobStatus.FINISHED)
    }
}
