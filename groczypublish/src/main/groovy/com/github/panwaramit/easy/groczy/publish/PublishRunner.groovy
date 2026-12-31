package com.github.panwaramit.easy.groczy.publish

import de.hybris.platform.core.PK
import de.hybris.platform.cronjob.enums.CronJobResult
import de.hybris.platform.cronjob.model.CronJobModel
import de.hybris.platform.servicelayer.cronjob.CronJobService
import de.hybris.platform.servicelayer.model.ModelService
import de.hybris.platform.servicelayer.search.FlexibleSearchQuery
import de.hybris.platform.servicelayer.search.FlexibleSearchService
import de.hybris.platform.task.RetryLaterException
import de.hybris.platform.task.TaskModel
import de.hybris.platform.task.TaskRunner
import de.hybris.platform.task.TaskService
import groovy.transform.CompileStatic
import jakarta.annotation.Resource
import org.slf4j.Logger
import org.slf4j.LoggerFactory

/**
 * Runs the publishing job once for each installed extension. Several extensions are often installed in a row: their orders wait for
 * each other, and one run serves all that were waiting when it started.
 * <p>
 * Only the oldest order may start the job. Two orders that both saw no running job would start it twice in the same instant, on two
 * nodes too, and SAP Commerce lets only one of two synchronisations of a catalog run: the other copies nothing.
 * <p>
 * It starts the job in the background and looks again later. A task runs in a transaction, and the synchronisation has threads of its
 * own: they would not find what this transaction has not saved yet.
 */
@CompileStatic
class PublishRunner implements TaskRunner<TaskModel> {

    private static final Logger LOG = LoggerFactory.getLogger(PublishRunner)
    private static final int RETRIES = 30
    private static final long DELAY = 5000L

    @Resource
    CronJobService cronJobService

    @Resource
    ModelService modelService

    @Resource
    FlexibleSearchService flexibleSearchService

    @Override
    void run(TaskService taskService, TaskModel task) throws RetryLaterException {
        CronJobModel job = task.contextItem as CronJobModel
        if (oldest(task) != task.pk) {
            throw later('An older order comes first')
        }
        modelService.refresh(job)
        if (cronJobService.isRunning(job)) {
            throw later('The job is running')
        }
        if (job.startTime?.after(task.creationtime)) {
            if (job.result == CronJobResult.SUCCESS) {
                return
            }
            if ((task.retry ?: 0) >= RETRIES) {
                LOG.error('The catalogs are not published. Look at the log of the job {} and start it in Backoffice.', job.code)
                return
            }
        }
        cronJobService.performCronJob(job, false)
        throw later('The job has started')
    }

    @Override
    void handleError(TaskService taskService, TaskModel task, Throwable error) {
        LOG.error('The catalogs are not published. Start the job in Backoffice.', error)
    }

    /**
     * A finished order is deleted. One that failed for good stays, and must not hold up the others.
     * <p>
     * It asks for the key only. SAP Commerce loads an item after the search, and another node can finish and delete that order in between.
     */
    private PK oldest(TaskModel task) {
        def query = new FlexibleSearchQuery('SELECT {pk} FROM {Task} WHERE {runnerBean} = ?bean AND {contextItem} = ?job ' +
                'AND ({failed} IS NULL OR {failed} = ?no) AND {expirationTimeMillis} > ?now ORDER BY {creationtime}, {pk}')
        query.addQueryParameters([bean: task.runnerBean, job: task.contextItem, no: false, now: System.currentTimeMillis()])
        query.count = 1
        query.disableCaching = true
        query.resultClassList = [PK]
        return flexibleSearchService.<PK> search(query).result.find() ?: task.pk
    }

    private static RetryLaterException later(String why) {
        def later = new RetryLaterException(why)
        later.delay = DELAY
        later.method = RetryLaterException.Method.LINEAR
        later.rollBack = false
        return later
    }
}
