package com.github.panwaramit.easy.groczy.publish

import de.hybris.platform.cronjob.enums.CronJobResult
import de.hybris.platform.cronjob.model.CronJobModel
import de.hybris.platform.servicelayer.cronjob.CronJobService
import de.hybris.platform.servicelayer.model.ModelService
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

    @Override
    void run(TaskService taskService, TaskModel task) throws RetryLaterException {
        CronJobModel job = task.contextItem as CronJobModel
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

    private static RetryLaterException later(String why) {
        def later = new RetryLaterException(why)
        later.delay = DELAY
        later.method = RetryLaterException.Method.LINEAR
        later.rollBack = false
        return later
    }
}
