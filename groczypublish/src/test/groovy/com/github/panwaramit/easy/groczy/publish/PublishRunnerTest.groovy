package com.github.panwaramit.easy.groczy.publish

import de.hybris.platform.cronjob.enums.CronJobResult
import de.hybris.platform.cronjob.model.CronJobModel
import de.hybris.platform.servicelayer.cronjob.CronJobService
import de.hybris.platform.servicelayer.model.ModelService
import de.hybris.platform.servicelayer.search.FlexibleSearchService
import de.hybris.platform.servicelayer.search.SearchResult
import de.hybris.platform.task.RetryLaterException
import de.hybris.platform.task.TaskModel
import de.hybris.platform.task.TaskService
import spock.lang.Specification

/** Two runs at once made search jobs twice, and a repeating trigger ran them each second. Neither may come back. */
class PublishRunnerTest extends Specification {

    static final Date INSTALLED = new Date(1_000_000L)

    def jobs = Mock(CronJobService)
    def waiting = []
    def search = Stub(FlexibleSearchService) { search(_) >> { Stub(SearchResult) { getResult() >> waiting } } }
    def runner = new PublishRunner(cronJobService: jobs, modelService: Stub(ModelService), flexibleSearchService: search)
    def job = Stub(CronJobModel)
    def tasks = Stub(TaskService)

    private TaskModel task(int retry = 0) {
        return Stub(TaskModel) { getContextItem() >> job; getCreationtime() >> INSTALLED; getRetry() >> retry }
    }

    def "it waits while the job runs"() {
        when:
        runner.run(tasks, task(100))

        then:
        1 * jobs.isRunning(job) >> true
        0 * jobs.performCronJob(*_)
        thrown(RetryLaterException)
    }

    def "of two orders at the same moment only the older one starts the job"() {
        given: 'neither sees a running job'
        job.getStartTime() >> new Date(INSTALLED.time - 10_000L)
        def older = task()
        def newer = task()
        waiting << older

        when:
        runner.run(tasks, newer)

        then:
        0 * jobs.performCronJob(*_)
        thrown(RetryLaterException)

        when:
        runner.run(tasks, older)

        then:
        1 * jobs.performCronJob(job, false)
        thrown(RetryLaterException)
    }

    def "it starts the job in the background, because a task is a transaction"() {
        given: 'the last run was before this installation'
        job.getResult() >> CronJobResult.SUCCESS
        job.getStartTime() >> new Date(INSTALLED.time - 10_000L)

        when:
        runner.run(tasks, task())

        then:
        1 * jobs.performCronJob(job, false)
        def later = thrown(RetryLaterException)
        !later.rollBack
    }

    def "a run that started after the installation serves it too"() {
        given:
        job.getResult() >> CronJobResult.SUCCESS
        job.getStartTime() >> new Date(INSTALLED.time + 10_000L)

        when:
        runner.run(tasks, task())

        then:
        0 * jobs.performCronJob(*_)
    }

    def "a failure is tried again, but not for ever"() {
        given:
        job.getResult() >> CronJobResult.ERROR
        job.getStartTime() >> new Date(INSTALLED.time + 10_000L)

        when:
        runner.run(tasks, task(1))

        then:
        1 * jobs.performCronJob(job, false)
        thrown(RetryLaterException)

        when:
        runner.run(tasks, task(30))

        then:
        0 * jobs.performCronJob(*_)
        noExceptionThrown()
    }
}
